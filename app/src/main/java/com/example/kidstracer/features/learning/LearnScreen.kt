@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalTextApi::class, ExperimentalLayoutApi::class)

package com.example.kidstracer.features.learning

import com.example.kidstracer.ui.Text
import com.example.kidstracer.ui.counted
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedContent
import com.example.kidstracer.ui.KidsColors
import com.example.kidstracer.ui.enters
import com.example.kidstracer.ui.ChunkyButton
import androidx.compose.foundation.ScrollState
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.scale
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.ExperimentalTextApi
import com.example.kidstracer.features.abacus.Abacus
import com.example.kidstracer.features.abacus.AbacusCanvas
import com.example.kidstracer.features.abacus.AbacusKind
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.ui.LessonStageIndicator
import com.example.kidstracer.ui.AnswerButton
import com.example.kidstracer.ui.Answers
import com.example.kidstracer.ui.FitPage
import com.example.kidstracer.ui.InPage
import com.example.kidstracer.ui.MascotFeedback
import com.example.kidstracer.ui.art.Owl
import com.example.kidstracer.ui.art.PrizeScene
import com.example.kidstracer.ui.art.SceneBox
import com.example.kidstracer.ui.art.Scenery
import com.example.kidstracer.ui.art.StoryArt
import com.example.kidstracer.ui.art.StoryStage
import com.example.kidstracer.ui.art.TutuOwl
import com.example.kidstracer.ui.PrimaryActionButton
import com.example.kidstracer.ui.SoftCard
import com.example.kidstracer.ui.StarRow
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

/** One star for a start, two when it is nearly there, three when the child can do it alone. */
@Composable
private fun LevelStars(m: Mastery?, size: TextUnit = 18.sp) {
    val n = when (m) { null -> 0; Mastery.INTRODUCED, Mastery.PRACTISING -> 1; Mastery.DEVELOPING -> 2; Mastery.MASTERED, Mastery.RETAINED -> 3 }
    Text("★★★".take(n) + "☆☆☆".take(3 - n), fontSize = size, color = if (n == 0) Color(0xFF9A8F7B) else Color(0xFFB26A00), modifier = Modifier.semantics { contentDescription = m?.label ?: "New" })
}

/**
 * Guided learning. A lesson is not "trace it ten times": the child meets the idea, counts or sees it,
 * traces it, finds it among look-alikes and finally remembers it with nothing to copy. What they
 * can do alone (not how fast) sets their level, and things they know come back after 1, 3, 7, 14 and 30 days.
 */
@Composable
fun LearnScreen(onBack: () -> Unit, startJourney: String? = null, startItem: String? = null, startRevision: Boolean = false, path: String? = null, onCheck: () -> Unit = {}, onShelf: () -> Unit = {}, onWords: () -> Unit = {}, onSentences: () -> Unit = {}) {
    val context = LocalContext.current
    val content = remember {
        runCatching { Content.parse(context.assets.open("learning_journeys.json").bufferedReader().use { it.readText() }) }.getOrNull()
    }
    val progress = remember { ProgressRepository(SharedPrefsStore(context)) }
    val student = remember { progress.current() }
    val tracker = remember { MasteryTracker(SharedPrefsStore(context)) }
    var journeyId by rememberSaveable { mutableStateOf(startJourney) }
    var itemId by rememberSaveable { mutableStateOf(startItem) }
    var revision by rememberSaveable { mutableStateOf(startRevision) }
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

    // Back goes one page up: from a lesson to its list, from the list to the trail. After that the app's own back takes over.
    BackHandler(enabled = journey != null) { if (item != null) { itemId = null; refresh++ } else journeyId = null }
    // Where the child was on the trail, and on each list, is kept while a lesson is open.
    val trailScroll = rememberScrollState()
    val listScroll = rememberSaveable(journeyId, saver = ScrollState.Saver) { ScrollState(0) }
    if (journey != null && item != null) {
        LessonScreen(
            journey = journey, item = item, pictures = content.pictures, sounds = remember { content.sounds }, onHome = onBack, revision = revision, tracker = tracker, learner = student.id,
            onExit = { itemId = null; refresh++ },
            onNext = { next -> itemId = next; revision = false; refresh++ },
        )
        return
    }

    val levels = remember(refresh) { tracker.all(student.id) }
    val due = remember(refresh) { tracker.due(student.id) }
    val plan = remember { PlanBook(SharedPrefsStore(context)).of(student.id) }
    val planned = remember(plan) { content.journeys.map { it.id }.filter { it in plan?.journeys.orEmpty() } }

    Column(Modifier.fillMaxSize().verticalScroll(if (journey == null) trailScroll else listScroll).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (journey != null) journeyId = null else onBack() }) { Text("‹ Back") }
            Text(journey?.title ?: content.paths.firstOrNull { it.id == path }?.title ?: "Learn", style = MaterialTheme.typography.titleLarge)
        }
        if (journey == null) {
            val scene = when (path) { "reading" -> Scenery.Place.READING; "maths", "shapes" -> Scenery.Place.MATHS; "science" -> Scenery.Place.SCIENCE; else -> null }
            if (scene != null) SceneBox(scene, 170.dp) { TutuOwl(Owl.Mood.HAPPY, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).size(96.dp), playful = true) }
            Text("Hello, ${student.name}! 👋", style = MaterialTheme.typography.headlineSmall)
            Text("What would you like to learn today?")
            val dueItems = due.mapNotNull { r -> content.journeys.firstNotNullOfOrNull { j -> j.items.firstOrNull { it.id == r.itemId }?.let { j to it } } }
            if (dueItems.isNotEmpty()) {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF8E1))) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("⏰ Time to remember!", style = MaterialTheme.typography.titleMedium)
                        Text("These are ready to practise again:", style = MaterialTheme.typography.bodySmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            dueItems.take(6).forEach { (j, due1) ->
                                AssistChip(onClick = { journeyId = j.id; itemId = due1.id; revision = true }, label = { Text(due1.name, fontSize = 20.sp) })
                            }
                        }
                    }
                }
            }
            if (path == null || path == "reading") ChunkyButton(onShelf, Modifier.fillMaxWidth(), face = Color(0xFFFFE9A8), edge = Color(0xFFD9BE6A)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("📖", fontSize = 34.sp, modifier = Modifier.clearAndSetSemantics { })
                    Column(Modifier.weight(1f)) {
                        Text("Stories just for me", style = MaterialTheme.typography.titleLarge, color = KidsColors.slate)
                        Text("The next story fits how you read.", style = MaterialTheme.typography.bodyMedium, color = KidsColors.slate)
                    }
                }
            }
            if (path == null || path == "reading") ChunkyButton(onWords, Modifier.fillMaxWidth(), face = Color(0xFFCDEFCB), edge = Color(0xFF93C48F)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("🪜", fontSize = 34.sp, modifier = Modifier.clearAndSetSemantics { })
                    Column(Modifier.weight(1f)) {
                        Text("New words", style = MaterialTheme.typography.titleLarge, color = KidsColors.slate)
                        Text("Easy, medium or hard. New ones every time.", style = MaterialTheme.typography.bodyMedium, color = KidsColors.slate)
                    }
                }
            }
            if (path == null || path == "reading") ChunkyButton(onSentences, Modifier.fillMaxWidth(), face = Color(0xFFD6E8FF), edge = Color(0xFF9DBCE0)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("🧩", fontSize = 34.sp, modifier = Modifier.clearAndSetSemantics { })
                    Column(Modifier.weight(1f)) {
                        Text("Build a sentence", style = MaterialTheme.typography.titleLarge, color = KidsColors.slate)
                        Text("Put the words in order. The picture helps.", style = MaterialTheme.typography.bodyMedium, color = KidsColors.slate)
                    }
                }
            }
            if (path == null || content.paths.any { it.id == path && StartCheck.canCheck(content, it) }) OutlinedButton(onClick = onCheck, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("🧭  Find my starting place") }
            val trail = content.paths.firstOrNull { it.id == path }
            if (trail != null) LessonTrail(place = scene ?: Scenery.Place.MATHS, stops = remember(refresh, path) { Trail.of(content, trail, levels, Placement(SharedPrefsStore(context)).all(student.id)[path]) }) { journeyId = it }
            // With a plan, its lessons come first. The others stay open under them.
            else (content.journeys.filter { it.id in planned } + content.journeys.filter { it.id !in planned }).forEachIndexed { n, j ->
                if (planned.isNotEmpty() && n == 0) Text("🎒  My plan: ${plan?.name}", style = MaterialTheme.typography.titleLarge)
                if (planned.isNotEmpty() && n == planned.size) Text("🔭  More to explore", style = MaterialTheme.typography.titleLarge)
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
            // A sentence or a group of sums needs a whole line.
            val (sentences, tiles) = journey.items.partition { it.isWide }
            sentences.forEach {
                ChunkyButton({ itemId = it.id; revision = false }, Modifier.fillMaxWidth(), line = KidsColors.whiteEdge) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        // The picture of a sentence would give away what it says.
                        if (it.sentence == null) Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0xFFFFF1D6)), contentAlignment = Alignment.Center) { Text(it.emoji, fontSize = 26.sp, modifier = Modifier.clearAndSetSemantics { }) }
                        Text(it.symbol, Modifier.weight(1f), fontSize = 20.sp, color = KidsColors.slate)
                        LevelStars(levels[it.id]?.level)
                    }
                }
            }
            tiles.chunked(5).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { it ->
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                                .background(levelColor(levels[it.id]?.level)).clickable { itemId = it.id; revision = false },
                            contentAlignment = Alignment.Center,
                        ) { Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(it.symbol, fontSize = if (it.symbol.length > 2) 18.sp else 28.sp); LevelStars(levels[it.id]?.level, 10.sp) } }
                    }
                    repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("★ tried it   ★★ almost there   ★★★ can do it alone", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun LessonScreen(
    journey: Journey, item: LearningItem, pictures: Map<String, String>, sounds: Map<String, List<String>>, revision: Boolean, tracker: MasteryTracker, learner: String, onHome: () -> Unit,
    onExit: () -> Unit, onNext: (String?) -> Unit,
) {
    val library = rememberStrokeLibrary()
    val voice = rememberLessonVoice()
    // Revision starts with remembering, not with being shown the answer again.
    val steps = remember(item.id, revision) {
        QuestionFactory.lessonSteps(journey, item).let { s -> if (revision) s.filter { it != StepKind.MEET } else s }
    }
    val context = LocalContext.current
    val store = remember { SharedPrefsStore(context) }
    val attempts = remember { LessonAttempts(store) }
    // The whole lesson is on disk after every answer. Only its id is kept with the screen, to know it again after a restart.
    var onScreen by rememberSaveable(item.id) { mutableStateOf("") }
    var attempt by remember(item.id) { mutableStateOf(attempts.open(learner, item.id, revision, steps, onScreen)) }
    LaunchedEffect(attempt.id) { onScreen = attempt.id }
    val resumed = remember(item.id) { attempt.step > 0 && !attempt.done }
    fun change(a: LessonAttempt) { attempt = a; attempts.save(learner, a) }
    fun next() = change(attempt.next())
    val stepIdx = attempt.step
    var outcome by remember(item.id) { mutableStateOf<ItemRecord?>(null) }
    val nextItem = journey.items.getOrNull(journey.items.indexOfFirst { it.id == item.id } + 1)

    var earned by remember(item.id) { mutableStateOf<RewardBook.Earned?>(null) }

    fun finish() {
        if (outcome == null) {
            val f = LessonRecorder(store).finish(learner, attempt)
            attempt = f.attempt; outcome = f.record; earned = f.earned
        }
    }

    val kind = steps.getOrNull(stepIdx)
    if (kind == null) {
        LaunchedEffect(item.id) { finish() }
        val rec = outcome
        LaunchedEffect(rec != null, voice.ready) { if (rec != null) voice.say("Well done! The ${item.name.replace(" + ", " and ")} lesson is finished.") }
        FitPage(gap = 12.dp, align = Alignment.CenterHorizontally) {
            // A medal when every answer was right at the first try.
            PrizeScene(mood = if (attempt.answers.isNotEmpty() && attempt.answers.all { it.correct } && attempt.hinted.isEmpty()) Owl.Mood.PROUD else Owl.Mood.CHEER) { Confetti(play = earned != null) }
            Text("${item.name} lesson done!", style = MaterialTheme.typography.headlineMedium)
            StarRow(Stars.forLesson(attempt.answers.map { it.correct }, attempt.hinted.size))
            earned?.let { e ->
                if (e.newSticker) NewStickerCard(item)
                DailyAdventure(e.doneToday, celebrate = e.goalReachedNow)
                if (e.doneToday >= RewardBook.DAILY_GOAL) Text(ENOUGH, textAlign = TextAlign.Center)
            }
            if (rec != null) {
                Text("Level: ${rec.level.label}", style = MaterialTheme.typography.titleLarge)
                Text(rec.level.blurb)
                if (rec.dueMs > 0) {
                    val d = daysUntil(rec.dueMs, System.currentTimeMillis())
                    Text(if (d == 0) "We'll practise it again very soon." else "We'll practise it again in ${counted(d, "day")}.", style = MaterialTheme.typography.bodyMedium)
                }
                if (attempt.hinted.isNotEmpty() || attempt.answers.any { !it.correct }) Text("Practising with help is how we learn. Try again to do it all on your own!", textAlign = TextAlign.Center)
            }
            // The sentence as a picture, once the child has worked it out alone.
            if (item.sentence != null) remember(item.id) { StoryArt.of(item.symbol) }?.let { StoryStage(it, Modifier.widthIn(max = 520.dp)) }
            item.experiment?.let { SoftCard { Text("🏠  Try it for real", style = MaterialTheme.typography.titleMedium); Text(it.home) } }
            item.story?.let { InPage { StoryShow(remember(item.id) { StoryScene.of(it, pictures) }, voice, sounds) } }
            PrimaryActionButton("Back to today's plan", onHome, Modifier.fillMaxWidth())
            if (nextItem != null) OutlinedButton(onClick = { onNext(nextItem.id) }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Next: ${nextItem.name}") }
            OutlinedButton(onClick = onExit, Modifier.fillMaxWidth().height(52.dp)) { Text("Back to the list") }
        }
        return
    }

    // Tracing scrolls by itself. Inside a second scrolling page its lower buttons end up off a small screen.
    val page: @Composable (@Composable ColumnScope.() -> Unit) -> Unit = { inside ->
        if (kind == StepKind.TRACE) Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = inside)
        else FitPage(scroll = remember(attempt.id, stepIdx) { ScrollState(0) }, content = inside)
    }
    page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onExit) { Text("✕ Stop") }
            LessonStageIndicator(stages = steps.map { it.label }, current = stepIdx, modifier = Modifier.weight(1f))
            if (voice.ready) TextButton(onClick = { voice.soundOn = !voice.soundOn; if (!voice.soundOn) voice.stopSpeaking() }) {
                Text(if (voice.soundOn) "🔊" else "🔇", fontSize = 22.sp, modifier = Modifier.semantics { contentDescription = if (voice.soundOn) "Sound on" else "Sound off" })
            }
        }
        if (resumed) Text("Carrying on where you stopped.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF2E7D32))

        val rnd = remember(attempt.id, kind) { Random(attempt.seed * 31 + kind.ordinal) }
        // Tracing fills the page, everything else is as high as it needs.
        Column((if (kind == StepKind.TRACE) Modifier.weight(1f) else Modifier.fillMaxWidth()).enters("${attempt.id} $stepIdx"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (kind) {
            StepKind.MEET -> if (item.isText) MeetLittleWords(item, journey.littleWords, voice) { next() }
            else if (item.sums != null) MeetSums(item.sums, item.symbol, attempt.seed, voice) { next() }
            else if (item.idea != null) MeetIdea(item.idea, item.symbol, voice) { next() }
            else if (item.sorting != null) MeetGroups(item.sorting, item.symbol, voice) { next() }
            else if (item.chain.isNotEmpty()) MeetChain(item.chain, voice) { next() }
            else if (item.teams.isNotEmpty()) MeetTeams(item.teams, item.symbol, voice) { next() }
            else if (item.quiz != null) MeetQuiz(item.quiz, item.symbol, voice) { next() }
            else if (item.hands != null) MeetHandsOn(item.hands, item.symbol, voice) { next() }
            else if (item.experiment != null) MeetExperiment(item.experiment, item.symbol, voice) { next() }
            else if (item.truths.isNotEmpty()) MeetTruths(journey.title, item.truths[0].text.isNotEmpty(), voice) { next() }
            else if (item.fresh.isNotEmpty()) MeetSoundingOut(voice, sounds["cat"].orEmpty()) { next() }
            else if (item.gap != null) MeetLittleWord(item.symbol, item.gap, voice) { next() } else Meet(item, voice) { next() }
            StepKind.STORY -> item.story?.let { ReadStory(it, item.symbol, voice, sounds, onHelp = { change(attempt.hint(kind)) }) { next() } }
            StepKind.TRACE -> {
                if (library == null) {
                    Text("Tracing is not available.")
                    PrimaryActionButton("Next", { next() }, Modifier.fillMaxWidth())
                } else {
                    val spec = remember(item.id) { AssignmentSpec(title = item.symbol, input = item.symbol, repeats = 1, showNameLine = false) }
                    Box(Modifier.weight(1f)) {
                        TracingScreen(spec = spec, library = library, onBack = onExit, saveProgress = false, onDone = { all -> change(attempt.copy(traced = all).next()) })
                    }
                }
            }
            StepKind.ABACUS -> AbacusCard(
                item, voice,
                onHint = { change(attempt.hint(kind)) }, onResult = { firstTry -> change(attempt.answer(kind, Skill.of(kind, item, false), firstTry)) }, onNext = { next() },
            )
            StepKind.DECODE -> {
                val tasks = remember(attempt.id) { QuestionFactory.decode(item, rnd) }
                // Words from an earlier lesson are not new any more.
                val skill = remember(attempt.id) { if ((tracker.record(learner, item.id)?.attempts ?: 0) == 0) Skill.of(kind, item, false) else Skill.READING }
                DecodeCard(
                    id = attempt.id, tasks = tasks, words = item.fresh, voice = voice,
                    onHint = { change(attempt.hint(kind)) }, onResult = { part, right, slip, helped -> change(attempt.answer(kind, skill, right, slip, part, helped)) }, onNext = { next() },
                )
            }
            StepKind.TEAM -> {
                val tasks = remember(attempt.id) { LetterTeams.hear(item.teams, attempt.seed, rnd) }
                ChoiceParts(attempt.id, tasks, { tasks[it].hint }, voice, { change(attempt.hint(kind)) }, { part, right, helped -> change(attempt.answer(kind, Skill.of(kind, item, false), right, null, part, helped)) }) { next() }
            }
            StepKind.TEAM_READ -> DecodeCard(
                id = attempt.id, tasks = remember(attempt.id) { LetterTeams.read(item.teams, attempt.seed, rnd) }, words = remember(attempt.id) { LetterTeams.toRead(item.teams, attempt.seed) }, voice = voice,
                onHint = { change(attempt.hint(kind)) }, onResult = { part, right, _, helped -> change(attempt.answer(kind, Skill.of(kind, item, false), right, null, part, helped)) }, onNext = { next() },
            )
            StepKind.LAY, StepKind.ORDER, StepKind.TURNED, StepKind.CLOCK, StepKind.SET_CLOCK, StepKind.PAY, StepKind.LATER, StepKind.GEOMETRY, StepKind.ALGEBRA, StepKind.TENS_ONES, StepKind.GROUPS, StepKind.CALENDAR, StepKind.WHERE, StepKind.SIGNS, StepKind.PARTS -> item.hands?.let { h ->
                val onHint = { change(attempt.hint(kind)) }
                val onResult = { part: Int, right: Boolean, helped: Boolean -> change(attempt.answer(kind, Skill.of(kind, item, false), right, null, part, helped)) }
                when (kind) {
                    StepKind.LAY -> LayBlocksCard(attempt.id, h, remember(attempt.id) { HandsOnTasks.lengths(h.blocks!!, rnd) }, voice, onHint, onResult) { next() }
                    StepKind.ORDER -> OrderCard(attempt.id, h, remember(attempt.id) { HandsOnTasks.orders(h, rnd) }, voice, onHint, onResult) { next() }
                    StepKind.CLOCK -> ChoiceParts(attempt.id, remember(attempt.id) { HandsOnTasks.readClock(h.clock, rnd) }, { h.hint }, voice, onHint, onResult) { next() }
                    StepKind.GEOMETRY, StepKind.ALGEBRA, StepKind.TENS_ONES, StepKind.GROUPS, StepKind.CALENDAR, StepKind.WHERE, StepKind.SIGNS, StepKind.PARTS -> ChoiceParts(attempt.id, remember(attempt.id) { ShapeTasks.ask(h.shapes!!, rnd) }, { h.hint }, voice, onHint, onResult) { next() }
                    StepKind.LATER -> ChoiceParts(attempt.id, remember(attempt.id) { HandsOnTasks.later(h.clock, rnd) }, { h.hint }, voice, onHint, onResult) { next() }
                    StepKind.SET_CLOCK -> SetClockCard(attempt.id, h, remember(attempt.id) { HandsOnTasks.setClock(h.clock, rnd) }, voice, onHint, onResult) { next() }
                    StepKind.PAY -> PayCard(attempt.id, h, remember(attempt.id) { HandsOnTasks.pay(h, rnd) }, voice, onHint, onResult) { next() }
                    else -> TurnedCard(attempt.id, h, remember(attempt.id) { HandsOnTasks.shapes(rnd) }, voice, onHint, onResult) { next() }
                }
            }
            StepKind.QUIZ -> item.quiz?.let { z ->
                ChoiceParts(attempt.id, remember(attempt.id) { Quizzes.ask(z, rnd) }, { Quizzes.hint(z, it) }, voice, { change(attempt.hint(kind)) }, { part, right, helped -> change(attempt.answer(kind, z.skill, right, null, part, helped)) }) { next() }
            }
            StepKind.TRUTH -> {
                val tasks = remember(attempt.id) { Truths.ask(item, rnd) }
                // The second time round a sentence could be remembered instead of read.
                val skill = remember(attempt.id) { if ((tracker.record(learner, item.id)?.attempts ?: 0) == 0) Skill.of(kind, item, false) else Skill.SENTENCES }
                TruthCard(
                    id = attempt.id, tasks = tasks, voice = voice,
                    onHint = { change(attempt.hint(kind)) }, onResult = { part, right, slip, helped -> change(attempt.answer(kind, skill, right, slip, part, helped)) }, onNext = { next() },
                )
            }
            StepKind.PREDICT -> item.experiment?.let { e ->
                val q = remember(attempt.id) { Experiments.ask(kind, e, rnd)!! }
                GuessCard(e, q, voice) { g -> change(attempt.copy(guess = g).next()) }
            }
            StepKind.CHANGE -> {
                val changes = remember(attempt.id) { WordChain.changes(item.chain, sounds.keys.flatMap { it.toList() }.toSet(), rnd) }
                ChangeCard(
                    key = attempt.id, changes = changes, voice = voice,
                    onHint = { change(attempt.hint(kind)) }, onResult = { firstTry -> change(attempt.answer(kind, Skill.of(kind, item, false), firstTry)) }, onNext = { next() },
                )
            }
            StepKind.BUILD -> {
                val start = remember(attempt.id) { QuestionFactory.build(item, journey.items, rnd) }
                if (start == null) LaunchedEffect(kind) { next() } else BuildCard(
                    item = item, start = start, voice = voice,
                    onHint = { change(attempt.hint(kind)) }, onResult = { firstTry -> change(attempt.answer(kind, Skill.of(kind, item, false), firstTry)) }, onNext = { next() },
                )
            }
            else -> {
                val q = remember(attempt.id, kind) { QuestionFactory.forStep(kind, item, journey.items, rnd, attempt.seed) }
                val ask: @Composable () -> Unit = { if (q == null) LaunchedEffect(kind) { next() } else QuestionCard(
                    q = q, voice = voice,
                    onHint = { change(attempt.hint(kind)) },
                    slipOf = { Slip.of(kind, item, q, it, attempt.seed) },
                    onResult = { firstTryCorrect, heard, slip -> change(attempt.answer(kind, Skill.of(kind, item, heard), firstTryCorrect, slip)) },
                    onNext = { next() },
                ) }
                val e = item.experiment
                if (kind == StepKind.WATCH && e != null) {
                    WatchCard(attempt.id, e, attempt.guess, voice, ask)
                    // Only once the question is answered, so it does not give the answer away.
                    if (attempt.guess.isNotEmpty() && attempt.answers.any { it.kind == kind }) Text(Experiments.afterGuess(e, attempt.guess), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                } else ask()
            }
        }
        }
    }
}

/** Said when today's three lessons are done, so a child is told to stop and not pulled on. */
internal const val ENOUGH = "That is enough for today. Go and tell someone one thing you learned!"

/** One line at a time and no pictures, so the words are all the child has. Having a line read aloud is fine, and counts as help. */
@Composable
private fun ReadStory(story: Story, title: String, voice: LessonVoice, sounds: Map<String, List<String>>, onHelp: () -> Unit, onNext: () -> Unit) {
    var line by rememberSaveable(title) { mutableIntStateOf(0) }
    val last = line >= story.lines.lastIndex
    LaunchedEffect(title, voice.ready) { voice.say("Read the story on your own, one line at a time.") }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text("Line ${line + 1} of ${story.lines.size}", style = MaterialTheme.typography.bodyMedium)
        ReadLine(story.lines[line], voice, sounds, 36.sp, Modifier.heightIn(min = 150.dp), onHelp)
        if (voice.ready && voice.soundOn) Text("Stuck on a word? Tap it.", style = MaterialTheme.typography.bodyMedium)
        PrimaryActionButton(if (last) "I read the story" else "I read it", { voice.stopSpeaking(); if (last) onNext() else line++ }, Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (line > 0) OutlinedButton(onClick = { voice.stopSpeaking(); line-- }) { Text("‹ Line before") }
            if (voice.ready && voice.soundOn) OutlinedButton(onClick = { onHelp(); voice.readAloud(story.lines[line], slow = true) }) { Text("🔊 Read it to me") }
        }
    }
}

/** The treat after a story: its pictures, one line at a time, read aloud. The child sets the pace, so nothing plays on its own for long. */
@Composable
internal fun StoryShow(scenes: List<StoryScene>, voice: LessonVoice, sounds: Map<String, List<String>>, show: List<String> = scenes.map { it.line }) {
    var at by rememberSaveable { mutableIntStateOf(-1) }
    val scene = scenes.getOrNull(at)
    if (scene == null) {
        OutlinedButton(onClick = { at = 0 }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(if (at < 0) "🎬  Watch the story" else "🎬  Watch it again") }
        return
    }
    val pictures = remember(scenes) { StoryArt.of(show) }
    val pop = remember { Animatable(1f) }
    val run = remember { Animatable(0f) }
    LaunchedEffect(at) {
        run.snapTo(if (scene.runs) -1f else 0f)
        voice.readAloud(scene.line)
        pop.snapTo(0.6f); pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow))
        if (scene.runs) { run.animateTo(1f, tween(900)); run.animateTo(0f, tween(500)) }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // The words are written below, so a screen reader does not need the pictures too.
            val drawn = pictures[at]
            // The next page of the story comes in from the right, like turning a page.
            if (drawn != null) AnimatedContent(at, label = "page", transitionSpec = { (slideInHorizontally(tween(420)) { it } + fadeIn(tween(300))) togetherWith (slideOutHorizontally(tween(420)) { -it } + fadeOut(tween(300))) }) { n ->
                pictures.getOrNull(n)?.let { StoryStage(it, Modifier.widthIn(max = 520.dp)) }
            }
            else SceneBox(Scenery.Place.HOME, 200.dp, Modifier.clearAndSetSemantics { }) { Box(Modifier.matchParentSize().offset(y = if (scene.place?.spot == StoryScene.Spot.ON) 6.dp else 34.dp), contentAlignment = Alignment.Center) {
                val moving = Modifier.offset(x = (run.value * 90).dp).scale(pop.value)
                val p = scene.place
                if (p == null) Text(scene.pictures.joinToString(" "), fontSize = 56.sp, lineHeight = 68.sp, textAlign = TextAlign.Center, modifier = moving)
                else {
                    Text(p.where, fontSize = 84.sp, modifier = Modifier.offset(x = if (p.spot == StoryScene.Spot.BESIDE) 60.dp else 0.dp, y = if (p.spot == StoryScene.Spot.ON) 32.dp else 0.dp))
                    val (x, y) = when (p.spot) { StoryScene.Spot.ON -> 0.dp to (-42).dp; StoryScene.Spot.IN -> 0.dp to 10.dp; StoryScene.Spot.BESIDE -> (-70).dp to 16.dp }
                    Text(p.who, fontSize = 44.sp, modifier = Modifier.offset(x, y).then(moving))
                }
            } }
            ReadLine(scene.line, voice, sounds, 26.sp)
            PrimaryActionButton(if (at == scenes.lastIndex) "The end" else "What happens next?", { at++ }, Modifier.fillMaxWidth())
        }
    }
}

/** Before a sentence: the little words that cannot be sounded out yet. The sentence itself stays hidden, so reading it is the child's own work. */
@Composable
private fun MeetLittleWords(item: LearningItem, little: List<String>, voice: LessonVoice, onNext: () -> Unit) {
    val here = remember(item.id) { item.words.filter { it in little } }
    fun speak(slow: Boolean = false) = voice.say("Here are some little words. ${here.joinToString(". ")}. You know the other words already.", slow)
    LaunchedEffect(item.id, voice.ready) { speak() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Little words to know", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        here.forEach { w ->
            OutlinedButton(onClick = { voice.say(w) }, Modifier.fillMaxWidth().heightIn(min = 72.dp)) { Text(w, fontSize = 40.sp) }
        }
        Text("Tap a word to hear it. You know the other words already!", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        if (voice.ready) OutlinedButton(onClick = { speak(slow = true) }) { Text("🐢 Slowly") }
        Button(onClick = onNext, Modifier.fillMaxWidth().height(56.dp)) { Text("Next") }
    }
}

@Composable
private fun Meet(item: LearningItem, voice: LessonVoice, onNext: () -> Unit) {
    val isWord = item.blend.isNotEmpty()
    val said = when {
        item.quantity > 10 -> "This is the number ${item.symbol}. ${QuestionFactory.tens(item.quantity)}"
        item.quantity > 0 -> "This is the number ${item.symbol}. It means ${item.quantity}."
        isWord -> "This word says ${item.symbol}. Say it slowly with me: ${item.symbol}!"
        item.sound.isNotBlank() -> "The letter ${item.link(item.symbol.uppercase())}. Listen to the ${if (item.soundAtEnd) "end" else "start"} of ${item.cue}. ${item.cue}!"
        else -> "The letter ${item.symbol} is for ${item.cue}. Say it with me: ${item.cue}!"
    }
    val real = when {
        isWord -> item.blend.map { Say.Sound(it) } + Say.Words("Together, it says ${item.symbol}!")
        item.sound.isNotBlank() -> listOf(
            Say.Words("The letter ${item.link(item.symbol.uppercase())}. This is its sound."), Say.Sound(item.sound),
            Say.Words("Say it with me."), Say.Sound(item.sound),
        )
        else -> emptyList()
    }
    fun speak(slow: Boolean = false) {
        val sounds = real.filterIsInstance<Say.Sound>().map { it.phoneme }
        if (sounds.isNotEmpty() && voice.canPlay(sounds)) voice.perform(real, slow) else voice.say(said, slow)
    }
    LaunchedEffect(item.id, voice.ready) { speak() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(item.symbol, fontSize = if (item.symbol.length > 1) 88.sp else 120.sp)
        if (item.quantity > 10) {
            TenFrames(Dots(item.quantity))
            Text("${QuestionFactory.tens(item.quantity)} That is ${item.symbol}.", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        } else if (item.quantity > 0) {
            Text(QuestionFactory.row(item.emoji, item.quantity), fontSize = 36.sp, textAlign = TextAlign.Center)
            Text("This is the number ${item.symbol}. It means ${item.quantity}.", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        } else if (isWord) {
            Text(item.emoji, fontSize = 72.sp)
            Text(item.symbol.toList().joinToString("  ·  "), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Text("Say each sound, then say them together fast.", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        } else {
            Text(item.emoji, fontSize = 72.sp)
            Text(item.link(), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            if (item.sound.isNotBlank()) Text("Listen to the ${if (item.soundAtEnd) "end" else "start"} of ${item.cue}", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text("Say it out loud: ${item.cue}!", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            // Only for practice: nothing is counted, and "Next" is always there.
            val word = remember(item.id) { Question(StepKind.MEET, "", "", listOf(item.cue), 0, "", "", said = listOf(item.cue)) }
            var saidIt by remember(item.id) { mutableStateOf(false) }
            SpeakAnswer("meet ${item.id}", word, voice, enabled = true, practice = true) { saidIt = true; voice.say("Yes! ${item.cue}!") }
            if (saidIt) Text("⭐ You said ${item.cue}!", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
        if (voice.ready) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { speak() }) { Text("🔊 Hear it again") }
            OutlinedButton(onClick = { speak(slow = true) }) { Text("🐢 Slowly") }
        }
        Button(onClick = onNext, Modifier.fillMaxWidth().height(56.dp)) { Text("Next") }
    }
}

/** Shows what the lesson is about with one example: first the dots, then words, and the signs last. */
@Composable
private fun MeetSums(rule: SumRule, title: String, lesson: Long, voice: LessonVoice, onNext: () -> Unit) {
    val examples = remember(title, lesson) { QuestionFactory.examples(rule, lesson) }
    val sign = rule.kinds.joinToString(" ") {
        when (it) {
            SumKind.ADD -> "The sign + means: put them together."
            SumKind.TAKE_AWAY -> "The sign − means: take away."
            SumKind.PARTS -> "Different parts can make the same number."
        }
    }
    fun speak(slow: Boolean = false) = voice.say("$title. ${examples.joinToString(" ") { QuestionFactory.inWords(it) }} $sign", slow)
    LaunchedEffect(title, voice.ready) { speak() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        examples.forEach { f ->
            TenFrames(QuestionFactory.dotsFor(f), small = examples.size > 1)
            Text(QuestionFactory.inWords(f), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            if (f.kind != SumKind.PARTS) Text(QuestionFactory.inSigns(f), fontSize = 40.sp)
        }
        Text(sign, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (voice.ready) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { speak() }) { Text("🔊 Hear it again") }
            OutlinedButton(onClick = { speak(slow = true) }) { Text("🐢 Slowly") }
        }
        Button(onClick = onNext, Modifier.fillMaxWidth().height(56.dp)) { Text("Next") }
    }
}

@Composable
private fun MeetIdea(idea: NumberIdea, title: String, voice: LessonVoice, onNext: () -> Unit) {
    fun speak(slow: Boolean = false) = voice.say("$title. ${idea.teach}", slow)
    LaunchedEffect(title, voice.ready) { speak() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        NumberIdeas.exampleLine(idea)?.let { NumberLineView(it) }
        if (idea.kind == IdeaKind.MAKE_TEN) TenFrames(Dots(idea.example[0], orange = idea.example[1]))
        if (idea.kind == IdeaKind.PAIRS) Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            idea.example.forEach { n ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(NumberIdeas.pairs(n), fontSize = 22.sp, lineHeight = 32.sp)
                    Text("$n is ${NumberIdeas.parity(n)}", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        Text(idea.teach, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (voice.ready) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { speak() }) { Text("🔊 Hear it again") }
            OutlinedButton(onClick = { speak(slow = true) }) { Text("🐢 Slowly") }
        }
        Button(onClick = onNext, Modifier.fillMaxWidth().height(56.dp)) { Text("Next") }
    }
}

/** The groups with their things, and what makes each group belong together. Tap a group to hear about it. */
@Composable
private fun MeetGroups(sorting: Sorting, title: String, voice: LessonVoice, onNext: () -> Unit) {
    fun about(g: Group) = "${g.things.joinToString(", ") { it.word }}: ${g.name}. ${g.why}"
    fun speak(slow: Boolean = false) = voice.say("$title. ${sorting.groups.joinToString(" ") { about(it) }}", slow)
    LaunchedEffect(title, voice.ready) { speak() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        sorting.groups.forEach { g ->
            Card(Modifier.fillMaxWidth().clickable { voice.say(about(g)) }) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(g.label, style = MaterialTheme.typography.titleLarge)
                    if (sorting.beats.isNotEmpty()) g.things.forEach { t -> sorting.beats[t.word]?.let { BeatRow(it, voice, t.emoji) } }
                    else Row(Modifier.fillMaxWidth()) {
                        g.things.forEach { t ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(t.emoji, fontSize = 36.sp)
                                Text(t.word, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                            }
                        }
                    }
                    Text(g.why, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (voice.ready) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { speak() }) { Text("🔊 Hear it again") }
            OutlinedButton(onClick = { speak(slow = true) }) { Text("🐢 Slowly") }
        }
        Button(onClick = onNext, Modifier.fillMaxWidth().height(56.dp)) { Text("Next") }
    }
}

/** A line with marks, some numbers under it, jumps above it and maybe an arrow. */
@Composable
internal fun NumberLineView(line: NumberLine) {
    val measurer = rememberTextMeasurer()
    Canvas(Modifier.fillMaxWidth().height(140.dp).semantics { contentDescription = line.spoken }) {
        val pad = 16.dp.toPx(); val y = size.height * 0.53f; val unit = (size.width - 2 * pad) / line.max
        fun x(n: Int) = pad + n * unit
        val ink = Color(0xFF37474F); val orange = Color(0xFFE65100)
        drawLine(ink, Offset(x(0), y), Offset(x(line.max), y), 4f)
        var used = -1f   // where the last number of the first row ends
        for (n in 0..line.max step line.every) {
            val tall = if (n in line.labels) 9.dp.toPx() else 6.dp.toPx()
            drawLine(ink, Offset(x(n), y - tall), Offset(x(n), y + tall), 3f)
            if (n in line.labels) {
                val t = measurer.measure("$n", TextStyle(fontSize = 16.sp, color = if (n == line.from) orange else ink))
                // 10 and 11 do not fit side by side on a small phone, so the second one goes a row lower.
                val left = x(n) - t.size.width / 2f
                val low = left < used + 4.dp.toPx()
                if (!low) used = left + t.size.width
                drawText(t, topLeft = Offset(left, y + 12.dp.toPx() + if (low) t.size.height.toFloat() else 0f))
            }
        }
        line.from?.let { from ->
            drawCircle(orange, 6.dp.toPx(), Offset(x(from), y))
            repeat(line.hops) { h ->
                val a = x(from + h * line.hop); val b = x(from + (h + 1) * line.hop)
                val top = y - 34.dp.toPx()
                drawPath(Path().apply { moveTo(a, y - 6.dp.toPx()); quadraticBezierTo((a + b) / 2, top - 20.dp.toPx(), b, y - 6.dp.toPx()) }, orange, style = Stroke(3.dp.toPx()))
                if (h == line.hops - 1) drawCircle(orange, 5.dp.toPx(), Offset(b, y - 6.dp.toPx()))
            }
        }
        line.arrow?.let { n ->
            val tip = y - 11.dp.toPx(); val w = 8.dp.toPx()
            drawLine(orange, Offset(x(n), 8.dp.toPx()), Offset(x(n), tip - w), 4.dp.toPx())
            drawPath(Path().apply { moveTo(x(n), tip); lineTo(x(n) - w, tip - w * 1.4f); lineTo(x(n) + w, tip - w * 1.4f); close() }, orange)
        }
    }
}

/** Rows of five boxes, ten to a frame. */
@Composable
internal fun TenFrames(dots: Dots, small: Boolean = false) {
    val size = if (small) 28.dp else 44.dp
    Column(
        Modifier.semantics(mergeDescendants = true) { contentDescription = dots.spoken },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        dots.cells.chunked(10).forEach { frame ->
            Column {
                frame.chunked(5).forEach { row ->
                    Row {
                        row.forEach { c ->
                            Box(Modifier.size(size).border(1.dp, Color(0xFF5D4037)).background(Color.White).padding(5.dp), contentAlignment = Alignment.Center) {
                                when (c) {
                                    Dots.Cell.EMPTY -> Unit
                                    Dots.Cell.BLUE -> Box(Modifier.fillMaxSize().clip(CircleShape).background(Color(0xFF1565C0)))
                                    Dots.Cell.ORANGE -> Box(Modifier.fillMaxSize().clip(CircleShape).background(Color(0xFFFFB74D)).border(2.dp, Color(0xFFE65100), CircleShape))
                                    // Drawn, not written, so it looks the same with every font size.
                                    Dots.Cell.CROSSED -> Canvas(Modifier.fillMaxSize()) {
                                        drawCircle(Color(0xFFBBDEFB))
                                        drawLine(Color(0xFFB71C1C), Offset.Zero, Offset(this.size.width, this.size.height), 6f)
                                        drawLine(Color(0xFFB71C1C), Offset(this.size.width, 0f), Offset(0f, this.size.height), 6f)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The child makes the number on the abacus, by sliding beads or with the two buttons. */
@Composable
private fun AbacusCard(item: LearningItem, voice: LessonVoice, onHint: () -> Unit, onResult: (Boolean) -> Unit, onNext: () -> Unit) {
    val abacus = remember(item.id) { Abacus(AbacusKind.COUNTING_FRAME, 2) }
    var tick by remember(item.id) { mutableIntStateOf(0) }
    var misses by remember(item.id) { mutableIntStateOf(0) }
    var solved by remember(item.id) { mutableStateOf(false) }
    var note by remember(item.id) { mutableStateOf("") }
    var showHint by remember(item.id) { mutableStateOf(false) }
    val tens = QuestionFactory.tens(item.quantity)
    fun ask(slow: Boolean = false) = voice.say("Make ${item.symbol} on the abacus. The top beads are tens. The bottom beads are ones.", slow)

    fun check() {
        if (abacus.value == item.quantity) {
            if (misses == 0) onResult(true)
            solved = true; voice.say("Yes! $tens That is ${item.symbol}.")
        } else {
            if (misses == 0) onResult(false)
            misses++; note = "Good try! You made ${abacus.value}. Look at the tens, then the ones."; voice.say(note)
        }
    }

    LaunchedEffect(item.id, voice.ready) { ask() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Make ${item.symbol} on the abacus.", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (voice.ready) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { ask() }) { Text("🔊 Hear it") }
            OutlinedButton(onClick = { ask(slow = true) }) { Text("🐢 Slowly") }
        }
        Text("Top row: tens. Bottom row: ones. Slide beads to the right.", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        val state = tick.let { "${abacus.frameCount(0)} tens and ${abacus.frameCount(1)} ones" }
        Box(Modifier.semantics { contentDescription = state }) { AbacusCanvas(abacus, tick, onChanged = { tick++ }, enabled = !solved) }
        if (!solved) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { abacus.addBead(0); tick++ }) { Text("＋ a ten") }
                OutlinedButton(onClick = { abacus.addBead(1); tick++ }) { Text("＋ a one") }
                TextButton(onClick = { abacus.clear(); tick++ }) { Text("Clear") }
            }
            if (note.isNotEmpty()) MascotFeedback(note, thinking = true)
            PrimaryActionButton("Check", { check() }, Modifier.fillMaxWidth())
            TextButton(onClick = { if (!showHint) onHint(); showHint = true }) { Text("💡 Hint") }
            if (showHint) Text("$tens One bead in the top row is a whole ten.", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        } else {
            MascotFeedback("⭐ $tens That is ${item.symbol}!", cheer = true)
            PrimaryActionButton("Next", onNext, Modifier.fillMaxWidth())
        }
    }
}

/** The child taps letter tiles to make the word for the picture. Right letters stay, wrong ones go back to the tray. */
@Composable
private fun BuildCard(
    item: LearningItem, start: WordBuild, voice: LessonVoice,
    onHint: () -> Unit, onResult: (Boolean) -> Unit, onNext: () -> Unit,
) {
    var build by remember(item.id) { mutableStateOf(start) }
    var showHint by remember(item.id) { mutableStateOf(false) }
    fun ask(before: String = "", slow: Boolean = false) {
        val words = "${before}Build the word ${item.symbol}."
        if (voice.canPlay(item.blend)) voice.perform(listOf(Say.Words(words)) + item.blend.map { Say.Sound(it) }, slow)
        else voice.say("$words Say it slowly and listen for each sound.", slow)
    }

    fun tap(tile: Int) {
        val next = build.place(tile)
        if (next == build) return
        val firstFull = build.misses == 0
        build = next.settle()
        when {
            next.solved -> { if (firstFull) onResult(true); voice.say("Yes! You built ${item.symbol}!") }
            next.full -> { if (firstFull) onResult(false); ask(before = "Good try! Listen again. ") }
        }
    }

    LaunchedEffect(item.id, voice.ready) { ask() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Tap the letters to build the word.", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(item.emoji, fontSize = 72.sp)
        if (voice.ready) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { ask() }) { Text("🔊 Hear it") }
            OutlinedButton(onClick = { ask(slow = true) }) { Text("🐢 Slowly") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            build.slots.indices.forEach { i ->
                val letter = build.letterAt(i)
                Box(
                    Modifier.size(if (build.slots.size > 3) 62.dp else 72.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (build.solved) Color(0xFFC8E6C9) else if (letter != null) Color(0xFFFFF3E0) else Color(0xFFEEEEEE))
                        .clickable(enabled = letter != null && !build.solved, onClickLabel = "Take this letter back") { build = build.lift(i) },
                    contentAlignment = Alignment.Center,
                ) { Text(letter?.toString() ?: "_", fontSize = 40.sp) }
            }
        }
        if (!build.solved) {
            // At most three tiles in a row, so they stay large enough for small fingers.
            build.tiles.indices.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { i ->
                        Button(onClick = { tap(i) }, enabled = !build.used(i), modifier = Modifier.size(80.dp), contentPadding = PaddingValues(0.dp)) {
                            Text(build.tiles[i].toString(), fontSize = 36.sp)
                        }
                    }
                }
            }
            if (build.misses > 0) {
                val kept = build.slots.count { it != null }
                MascotFeedback(if (kept > 0) "Good try! The letters that are right stayed. Listen again for the others." else "Good try! Listen again to each sound.", thinking = true)
            }
            TextButton(onClick = { if (!showHint) onHint(); showHint = true }) { Text("💡 Hint") }
            if (showHint) Text("Say the word slowly. It starts with ${item.symbol.first()}.", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        } else {
            MascotFeedback(if (build.misses == 0) "⭐ You built ${item.symbol}!" else "✔ That's it! You built ${item.symbol}.", cheer = true)
            PrimaryActionButton("Next", onNext, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun QuestionCard(
    q: Question, voice: LessonVoice,
    /** The second value is true only when the child was asked with real recordings and never saw the version for no sound. */
    onHint: () -> Unit, slipOf: (picked: Int) -> Slip?, onResult: (firstTry: Boolean, heard: Boolean, slip: Slip?) -> Unit, onNext: () -> Unit,
) {
    val quiet = !voice.canPlay(q.sounds)
    var sawQuiet by remember(q) { mutableStateOf(false) }
    if (quiet) SideEffect { sawQuiet = true }
    val heard = q.sounds.isNotEmpty() && !quiet && !sawQuiet
    var wrongPicks by remember(q) { mutableStateOf(setOf<Int>()) }
    var slip by remember(q) { mutableStateOf<Slip?>(null) }
    var lastWrong by remember(q) { mutableStateOf(-1) }
    var solved by remember(q) { mutableStateOf(false) }
    var showHint by remember(q) { mutableStateOf(false) }
    var reported by remember(q) { mutableStateOf(false) }

    // One place decides what an answer means, whether it was tapped or spoken, so both are marked the same way.
    fun pick(i: Int) {
        if (solved || i in wrongPicks) return
        val isRight = i == q.answerIndex
        val firstTry = wrongPicks.isEmpty()
        if (isRight) {
            if (!reported) { onResult(firstTry, heard, null); reported = true }
            solved = true
        } else {
            slip = slipOf(i)
            lastWrong = i
            if (!reported && firstTry) { onResult(false, heard, slip); reported = true }
            wrongPicks = wrongPicks + i
        }
        voice.say(VoiceAnswers.feedback(q, isRight, firstTry, slip, i))
    }

    fun ask(slow: Boolean = false) = voice.perform(VoiceAnswers.script(q, voice::hasSound), slow)
    LaunchedEffect(q, voice.ready) { ask() }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val stimulus = if (quiet && q.quietStimulus.isNotEmpty()) q.quietStimulus else q.stimulus
        Text(if (quiet && q.quietPrompt.isNotEmpty()) q.quietPrompt else q.prompt, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (voice.ready) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { ask() }) { Text("🔊 Hear it") }
            OutlinedButton(onClick = { ask(slow = true) }) { Text("🐢 Slowly") }
        }
        SpeakAnswer(q, q, voice, enabled = !solved, onPick = ::pick)
        q.dots?.let { TenFrames(it) }
        q.line?.let { NumberLineView(it) }
        if (q.bars.isNotEmpty()) MeasuredBars(q.bars)
        if (stimulus.isNotEmpty()) Text(stimulus, fontSize = if ('\n' in stimulus) 22.sp else 40.sp, lineHeight = if ('\n' in stimulus) 32.sp else TextUnit.Unspecified, textAlign = TextAlign.Center)
        if (q.hintPicture.isNotEmpty() && (showHint || wrongPicks.isNotEmpty())) Text(q.hintPicture, fontSize = 28.sp, lineHeight = 40.sp, textAlign = TextAlign.Center)
        if (q.beats.isNotEmpty() && !solved) key(q) { ClapPad(voice) }
        Answers(q.options) { i, m ->
            // A new question gets new buttons, so an old jump or shake is not carried over.
            key(q, i) { AnswerButton(q.options[i], { pick(i) }, enabled = !solved && i !in wrongPicks, right = solved && i == q.answerIndex, wrong = i in wrongPicks, modifier = m) }
        }
        if (wrongPicks.isNotEmpty() && !solved) {
            MascotFeedback(VoiceAnswers.feedback(q, correct = false, firstTry = false, slip = slip, picked = lastWrong), thinking = true)
            SideBySide.of(q, lastWrong)?.let { SideBySideCard(it) }
        }
        if (q.beats.isNotEmpty() && (showHint || wrongPicks.isNotEmpty())) q.beats.forEach { BeatRow(it, voice) }
        if (!solved) {
            TextButton(onClick = { if (!showHint) onHint(); showHint = true }) { Text("💡 Hint") }
            if (showHint) Text(q.hint, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        } else {
            MascotFeedback(if (wrongPicks.isEmpty()) "⭐ ${q.praise.ifBlank { "Yes! Well done!" }}" else "✔ That's it! Now you know.", cheer = true)
            PrimaryActionButton("Next", onNext, Modifier.fillMaxWidth())
        }
    }
}
