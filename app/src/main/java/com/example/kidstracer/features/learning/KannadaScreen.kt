package com.example.kidstracer.features.learning

import com.example.kidstracer.features.worksheet.ui.detectDrawOrPinch
import com.example.kidstracer.ui.Text
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.text.TextPainter
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Canvas
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.Activity
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.ui.AnswerButton
import com.example.kidstracer.ui.Answers
import com.example.kidstracer.ui.FitPage
import com.example.kidstracer.ui.ChunkyButton
import com.example.kidstracer.ui.KidsColors
import com.example.kidstracer.ui.LessonStageIndicator
import com.example.kidstracer.ui.MascotFeedback
import com.example.kidstracer.ui.PrimaryActionButton
import com.example.kidstracer.ui.art.PrizeScene
import com.example.kidstracer.ui.enters
import kotlin.random.Random

private const val PRACTICE = "practice"
private const val FAMILIES = "families"

/** All Kannada lessons, and one lesson at a time. See [Kannada]. */
@Composable
fun KannadaScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val kannada = remember { LessonFiles.kannada(context) }
    val store = remember { SharedPrefsStore(context) }
    val learner = remember { ProgressRepository(store).current().id }
    val book = remember { KannadaBook(store) }
    val voice = rememberLessonVoice()
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var seed by rememberSaveable { mutableLongStateOf(0L) }
    var startedMs by rememberSaveable { mutableLongStateOf(0L) }
    var done by remember { mutableIntStateOf(0) }
    val marks = remember(done, open) { book.of(learner) }

    fun start(id: String) { startedMs = System.currentTimeMillis(); seed = startedMs; open = id }

    if (kannada == null) Column(Modifier.padding(16.dp)) { TextButton(onClick = onBack) { Text("‹ Back") }; Text("The Kannada lessons could not be loaded.") }
    else if (open == null) KannadaList(kannada, marks, voice, onBack, ::start)
    else if (open == FAMILIES) KannadaFamiliesScreen(KannadaFamilies.letters.filter { KannadaFamilies.id(it) in marks }.toSet(), voice, onBack = { voice.stopSpeaking(); open = null }) { letter, right, asked ->
        val old = book.of(learner); val id = KannadaFamilies.id(letter)
        book.save(learner, Kannada.after(old, listOf(id), listOf(id to (right * 2 > asked)), System.currentTimeMillis()))
        ProgressRepository(store).record(Activity.LESSON, id, right, asked, learner)
        done++
    }
    else {
        androidx.activity.compose.BackHandler { voice.stopSpeaking(); open = null }
        // The pages are made once from what was known at the start, also after the phone was turned.
        val pages = remember(open, seed) {
            val before = book.of(learner); val due = kannada.due(before, startedMs)
            kannada.sets.firstOrNull { it.id == open }?.let { kannada.lesson(it, due, Random(seed)) } ?: kannada.practice(due, Random(seed))
        }
        KannadaLesson("$open $seed", kannada.sets.firstOrNull { it.id == open }?.english ?: "Practise again", pages, voice, onBack = { voice.stopSpeaking(); open = null }) { proofs ->
            book.save(learner, Kannada.after(book.of(learner), pages.map { it.item.id }, proofs, System.currentTimeMillis()))
            ProgressRepository(store).record(Activity.LESSON, "kn:$open", proofs.count { it.second }, proofs.size, learner)
            done++
        }
    }
}

@Composable
private fun KannadaList(kannada: Kannada, marks: Map<String, KnMark>, voice: LessonVoice, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val next = kannada.next(marks)
    val due = kannada.due(marks, System.currentTimeMillis())
    Column(Modifier.fillMaxSize().verticalScroll(remember { ScrollState(0) }).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack) { Text("‹ Back") }
        Text("Kannada  ಕನ್ನಡ", style = MaterialTheme.typography.headlineMedium)
        Text("${kannada.items.count { marks[it.id]?.known == true }} of ${kannada.items.size} known", style = MaterialTheme.typography.bodyMedium)
        if (voice.started && !voice.kannadaReady) MascotFeedback("No Kannada voice on this phone yet. Ask a grown-up: Settings, Text-to-speech, Kannada.")
        if (due.isNotEmpty()) ChunkyButton({ onOpen(PRACTICE) }, Modifier.fillMaxWidth(), face = Color(0xFFFFE9A8), edge = Color(0xFFD9BE6A)) {
            Column(Modifier.fillMaxWidth()) {
                Text("🔁  Practise again", style = MaterialTheme.typography.titleLarge, color = KidsColors.slate)
                Text(due.take(Kannada.PRACTICE).joinToString("   ") { it.symbol }, style = MaterialTheme.typography.titleMedium, color = KidsColors.slate)
            }
        }
        kannada.sets.forEach { s ->
            val known = s.items.count { marks[it.id]?.known == true }
            val met = s.items.all { it.id in marks }
            ChunkyButton({ onOpen(s.id) }, Modifier.fillMaxWidth(), face = if (s == next) Color(0xFFDFF5DC) else Color.White) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.title, fontSize = 24.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = KidsColors.slate)
                        Text(s.english + if (s == next) "  ·  next" else "", style = MaterialTheme.typography.bodyMedium, color = KidsColors.slate)
                    }
                    Text(if (known == s.items.size) "⭐" else if (met) "$known of ${s.items.size}" else "", color = KidsColors.slate)
                }
            }
            // Once the signs have been met, every letter can take all of them.
            if (s.id == "signs-4") ChunkyButton({ onOpen(FAMILIES) }, Modifier.fillMaxWidth(), face = Color(0xFFD6E8FF), edge = Color(0xFF9DBCE0)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("ಗುಣಿತಾಕ್ಷರ", fontSize = 24.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = KidsColors.slate)
                        Text("Letter families", style = MaterialTheme.typography.bodyMedium, color = KidsColors.slate)
                    }
                    val seen = KannadaFamilies.letters.count { KannadaFamilies.id(it) in marks }
                    if (seen > 0) Text("$seen of ${KannadaFamilies.letters.size}", color = KidsColors.slate)
                }
            }
        }
        Text("Draft lessons: a Kannada teacher has not checked them yet.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun KannadaLesson(id: String, title: String, pages: List<KnPage>, voice: LessonVoice, onBack: () -> Unit, onDone: (List<Pair<String, Boolean>>) -> Unit) {
    var step by rememberSaveable(id) { mutableIntStateOf(0) }
    // What was shown at the first try, one entry for each page that proved something: "3+" or "3-".
    var proofs by rememberSaveable(id) { mutableStateOf(listOf<String>()) }
    fun result() = proofs.map { pages[it.dropLast(1).toInt()].item.id to it.endsWith("+") }
    fun next() { voice.stopSpeaking(); step++; if (step == pages.size) onDone(result()) }

    FitPage(scroll = remember(id, step) { ScrollState(0) }, gap = 14.dp, align = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            if (step < pages.size) LessonStageIndicator(pages.map { it.step.name.lowercase() }, step, Modifier.weight(1f))
        }
        Column(Modifier.fillMaxWidth().enters("$id $step"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (step >= pages.size) {
                val r = result(); val hard = r.filter { !it.second }.map { it.first }.distinct()
                LaunchedEffect(id) { voice.say("Well done!") }
                PrizeScene { Confetti(true) }
                Text("$title: done!", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                if (r.isNotEmpty()) Text("${r.count { it.second }} of ${r.size} right at the first try")
                if (hard.isNotEmpty()) Text("We will practise these again: " + hard.joinToString("   ") { h -> pages.first { it.item.id == h }.item.symbol }, textAlign = TextAlign.Center)
                PrimaryActionButton("Back to the lessons", onBack, Modifier.fillMaxWidth())
            } else {
                val p = pages[step]
                when (p.step) {
                    KnStep.MEET -> Meet("$id $step", p.item, voice, ::next)
                    KnStep.WRITE -> Write("$id $step", p.item, voice, ::next)
                    else -> Ask("$id $step", p, voice, onFirst = { right -> proofs = proofs + "$step${if (right) "+" else "-"}" }, ::next)
                }
            }
        }
    }
}

@Composable
private fun Meet(id: String, item: KnItem, voice: LessonVoice, onNext: () -> Unit) {
    fun tell(slow: Boolean = false) = voice.sayKannada(if (item.kind == KnKind.NAME && item.english.all { it.code < 0x80 }) item.english else "", if (item.say == item.word) item.say else "${item.say}. ${item.word}", slow)
    LaunchedEffect(id, voice.kannadaReady) { tell() }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!item.whole) Text(item.symbol, fontSize = 110.sp, lineHeight = 160.sp, fontWeight = FontWeight.Bold, color = KidsColors.slate)
        Text(if (item.kind == KnKind.NUMBER) apples(item.count) else item.emoji, fontSize = if (item.kind == KnKind.NUMBER) 34.sp else 72.sp, lineHeight = if (item.kind == KnKind.NUMBER) 44.sp else 88.sp, textAlign = TextAlign.Center)
        if (!item.rare) Text(item.word, fontSize = 40.sp, lineHeight = 60.sp, color = KidsColors.slate)
        Text("${item.roman}  ·  ${item.english}", style = MaterialTheme.typography.titleMedium)
        if (item.clue.isNotEmpty() && item.clue != item.english) Text(item.clue, fontSize = 22.sp, lineHeight = 34.sp, textAlign = TextAlign.Center)
        if (item.kind == KnKind.SIGN) Text("${item.symbol.removeSuffix(item.sign)}  +  ◌${item.sign}  =  ${item.symbol}", fontSize = 28.sp, lineHeight = 44.sp, color = KidsColors.slate)
        if (item.kind == KnKind.LETTER && item.inside) Text("Look for ${item.symbol} inside the word.", style = MaterialTheme.typography.bodyMedium)
    }
    if (voice.kannadaReady && voice.soundOn) OutlinedButton(onClick = { tell(slow = true) }) { Text("🔊 Say it slowly") }
    if (SayKannada.canHear(item.word)) SayItInKannada(id, item.word, voice)
    PrimaryActionButton("Next", onNext, Modifier.fillMaxWidth())
}

/** The child writes over the letter. Nothing is scored, because the app has no checked stroke order for Kannada, but only real writing gets "Next". See [WriteOver]. */
@Composable
private fun Write(id: String, item: KnItem, voice: LessonVoice, onNext: () -> Unit) {
    // Measured from the middle of the paper, where the letter stands. On a low screen the paper changes its size when Tutu speaks, and the writing has to stay on the letter.
    val strokes = remember(id) { mutableStateListOf<List<Offset>>() }
    var now by remember(id) { mutableStateOf(listOf<Offset>()) }
    var paper by remember { mutableStateOf(IntSize.Zero) }
    var letter by remember(id) { mutableStateOf<TextLayoutResult?>(null) }
    val middle = Offset(paper.width / 2f, paper.height / 2f)
    val centre by rememberUpdatedState(middle)
    val rule = remember(paper, letter) { letter?.takeIf { paper.width > 0 && paper.height > 0 }?.let { writeOver(it, paper) } }
    val lines = strokes.toList()
    val written = remember(lines, rule) { rule?.done(lines.map { l -> l.map { Spot((it.x + middle.x) / paper.width, (it.y + middle.y) / paper.height) } }) == true }
    LaunchedEffect(id, voice.kannadaReady) { voice.sayKannada("Write over the letter with your finger.", item.say) }
    Text(if (item.kind == KnKind.NUMBER) "Write over the number" else "Write over the letter", style = MaterialTheme.typography.titleLarge)
    Box(
        Modifier.widthIn(max = 380.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(24.dp)).background(Color.White).border(2.dp, KidsColors.whiteEdge, RoundedCornerShape(24.dp)).clipToBounds()
            .onSizeChanged { paper = it }
            .semantics { contentDescription = "Writing space for ${item.symbol}" }
            .pointerInput(id) { detectDrawOrPinch({ now = listOf(it - centre) }, { now = now + (it - centre) }, { strokes += now; now = emptyList() }, { now = emptyList() }, { _, _, _ -> }) },
        contentAlignment = Alignment.Center,
    ) {
        Text(item.symbol, fontSize = if (item.symbol.length > 1) 150.sp else 210.sp, color = Color(0xFFDCE6F2), maxLines = 1, onTextLayout = { letter = it })
        Canvas(Modifier.fillMaxSize()) {
            (strokes + listOf(now)).filter { it.isNotEmpty() }.forEach { l ->
                val path = Path().apply { moveTo(l[0].x, l[0].y); l.drop(1).forEach { lineTo(it.x, it.y) }; translate(middle) }
                drawPath(path, KidsColors.coral, style = Stroke(12.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
    OutlinedButton(onClick = { strokes.clear() }, enabled = strokes.isNotEmpty()) { Text("Try again") }
    PrimaryActionButton(if (written) "Next" else "Skip writing", onNext, Modifier.fillMaxWidth())
    // Below the buttons, so that nothing moves away from the finger.
    if (written) MascotFeedback("⭐ Well done!", cheer = true)
    else if (strokes.isNotEmpty()) MascotFeedback("Keep going! Write over all of the grey ${if (item.kind == KnKind.NUMBER) "number" else "letter"}. To start again, tap Try again.", thinking = true, comeIntoView = false)
}

/** Draws the grey letter small, exactly where it stands on the paper, to learn which spots belong to it. */
private fun writeOver(letter: TextLayoutResult, paper: IntSize): WriteOver {
    val n = WriteOver.SIZE
    val image = ImageBitmap(n, n)
    Canvas(image).apply {
        scale(n / paper.width.toFloat(), n / paper.height.toFloat())
        translate((paper.width - letter.size.width) / 2f, (paper.height - letter.size.height) / 2f)
        TextPainter.paint(this, letter)
    }
    val pixels = image.toPixelMap()
    return WriteOver(n, BooleanArray(n * n) { pixels[it % n, it / n].alpha > 0.4f })
}

/** Without a Kannada voice the listening page only shows the letter to find again, and that is not counted as knowing it. */
@Composable
private fun Ask(id: String, p: KnPage, voice: LessonVoice, onFirst: (Boolean) -> Unit, onNext: () -> Unit) {
    var wrong by rememberSaveable(id) { mutableStateOf(listOf<Int>()) }
    var solved by rememberSaveable(id) { mutableStateOf(false) }
    val item = p.item
    val heard = voice.kannadaReady && voice.soundOn
    val listen = p.step == KnStep.LISTEN
    val read = p.step == KnStep.PICTURE && item.kind == KnKind.WORD
    val thing = when (item.kind) { KnKind.WORD, KnKind.NAME -> "word"; KnKind.NUMBER -> "number"; else -> "letter" }
    val ask = when {
        listen -> if (heard) "Listen. Which $thing is it?" else "Find the same $thing."
        read -> "Read the word. Which picture goes with it?"
        item.kind == KnKind.NUMBER -> "How many apples?"
        item.kind == KnKind.NAME -> "Which word fits?"
        item.rare -> "Which letter is this?"
        else -> "Which letter is missing?"
    }
    // The answer is only spoken when hearing it is the question, or together with the picture of the whole word.
    // The clue of a day or month is said too, for a child who does not read English yet.
    val clue = if (item.kind == KnKind.NAME && !listen) item.clueSaid else null
    fun tell(slow: Boolean = false) = if (clue != null) voice.sayKannada("$ask ${clue.first}", clue.second, slow) else voice.sayKannada(ask, if (listen) item.say else if (item.kind == KnKind.LETTER || item.kind == KnKind.SIGN) item.word else "", slow)
    LaunchedEffect(id, voice.kannadaReady, voice.ready) { if (!solved) tell() }

    Text(ask, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        when {
            listen -> Text(if (heard && !solved) "👂" else item.symbol, fontSize = 72.sp, lineHeight = 108.sp, color = KidsColors.slate)
            read -> Text(item.word, fontSize = 64.sp, lineHeight = 96.sp, color = KidsColors.slate)
            item.kind == KnKind.NUMBER -> Text(apples(item.count), fontSize = 38.sp, lineHeight = 50.sp, textAlign = TextAlign.Center)
            item.kind == KnKind.NAME -> Text(item.clue, fontSize = if (item.clue.length > 45) 22.sp else 34.sp, lineHeight = if (item.clue.length > 45) 32.sp else 52.sp, textAlign = TextAlign.Center, color = KidsColors.slate)
            item.rare -> Text(if (solved) item.symbol else item.roman, fontSize = 56.sp, lineHeight = 84.sp, color = KidsColors.slate)
            else -> {
                Text(item.emoji, fontSize = 64.sp, lineHeight = 80.sp)
                Text(if (solved) item.word else item.gap, fontSize = 48.sp, lineHeight = 72.sp, color = KidsColors.slate)
                Text("${item.roman}  ·  ${item.english}", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    if (heard && (listen || !read && item.kind != KnKind.NUMBER) || clue?.second == "" && voice.ready && voice.soundOn) OutlinedButton(onClick = { tell(slow = true) }) { Text("🔊 Hear it again") }
    Answers(p.options) { i, m ->
        key(id, i) {
            val o = p.options[i]
            AnswerButton(o, {
                if (!solved && i !in wrong) {
                    if (wrong.isEmpty() && (heard || !listen)) onFirst(o == p.right)
                    if (o == p.right) { solved = true; voice.sayKannada("Yes!", if (listen) item.say else item.word) } else { wrong = wrong + i; tell(slow = true) }
                }
            }, enabled = !solved && i !in wrong, right = solved && o == p.right, wrong = i in wrong, modifier = m)
        }
    }
    if (solved) {
        MascotFeedback((if (wrong.isEmpty()) "⭐ Yes! " else "✔ That's it! ") + "${item.word}: ${if (item.rare) item.roman else item.english}", cheer = true)
        PrimaryActionButton("Next", onNext, Modifier.fillMaxWidth())
    } else if (wrong.isNotEmpty()) MascotFeedback("Good try! Look again at the others.", thinking = true)
}

/** Five in a row, so that a bigger number can be seen as five and some more. */
private fun apples(n: Int) = List(n) { "🍎" }.chunked(5).joinToString("\n") { it.joinToString(" ") }
