package com.example.kidstracer.features.learning

import com.example.kidstracer.ui.Text
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import com.example.kidstracer.ui.AnswerButton
import com.example.kidstracer.ui.Answers
import com.example.kidstracer.ui.MascotFeedback
import com.example.kidstracer.ui.enters
import com.example.kidstracer.ui.PrimaryActionButton
import kotlin.math.cos
import kotlin.math.sin

private val LINE = Color(0xFF7E57C2)
private val BLOCK = Color(0xFFFFB74D)
private val EDGE = Color(0xFF5D4037)
private val PICKED = Color(0xFFC8E6C9)

@Composable
internal fun MeetHandsOn(h: HandsOn, title: String, voice: LessonVoice, onNext: () -> Unit) {
    LaunchedEffect(title, voice.ready) { voice.say("$title. ${h.teach}") }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        if (h.blocks != null) { LongLine(4, "A line that is 4 blocks long"); BlockRow(4) }
        if (h.clock > 0) ClockFace(ClockTime(if (h.clock == 3) 13 else 12), Modifier.size(180.dp))
        if (h.prices != null) CoinRow(HandsOnTasks.COINS)
        h.shapes?.let { ShapeTasks.example(it) }?.let { FigureView(it) }
        if (h.shapes == ShapeGoal.SQUARE) SquareLab()
        if (h.shapes == ShapeGoal.RAMP) RampLab()
        if (h.turned) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(0, 40, 200).forEach { ShapeView(TurnedShape(ShapeKind.TRIANGLE, it, it % 3, 0.9f), Modifier.size(84.dp)) }
        }
        Text(h.teach, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (voice.ready) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { voice.say(h.teach) }) { Text("🔊 Hear it again") }
            OutlinedButton(onClick = { voice.say(h.teach, slow = true) }) { Text("🐢 Slowly") }
        }
        PrimaryActionButton("Next", onNext, Modifier.fillMaxWidth())
    }
}

/** A purple line [n] blocks long, [from] blocks from the left. */
@Composable
private fun LongLine(n: Int, spoken: String, from: Int = 0, modifier: Modifier = Modifier) = Canvas(modifier.fillMaxWidth().height(28.dp).semantics { contentDescription = spoken }) {
    val unit = size.width / HandsOnTasks.WIDE
    drawRoundRect(LINE, Offset(from * unit, 4.dp.toPx()), Size(n * unit, size.height - 8.dp.toPx()), CornerRadius(6.dp.toPx()))
}

@Composable
private fun BlockRow(n: Int, spoken: String = "$n blocks") = Canvas(Modifier.fillMaxWidth().height(40.dp).semantics { contentDescription = spoken }) {
    val unit = size.width / HandsOnTasks.WIDE; val high = minOf(unit, size.height)
    repeat(n) { i ->
        drawRect(BLOCK, Offset(i * unit, 0f), Size(unit, high))
        drawRect(EDGE, Offset(i * unit, 0f), Size(unit, high), style = Stroke(2.dp.toPx()))
    }
}

/** Two lines with their blocks, both starting at the same place. */
@Composable
internal fun MeasuredBars(bars: List<Int>) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    bars.forEach { n -> LongLine(n, "A line of $n blocks"); BlockRow(n) }
}

/** Asks [count] things one after another. Each is counted on its own, by the first try. */
@Composable
private fun Parts(
    id: String, count: Int, hint: (Int) -> String, voice: LessonVoice, onHint: () -> Unit, onResult: (part: Int, right: Boolean, helped: Boolean) -> Unit, onNext: () -> Unit,
    ask: (Int) -> String, speak: (Int) -> String = ask, /** Parts that were done before, in an earlier sitting. */ before: Int = 0, one: @Composable ColumnScope.(at: Int, solved: Boolean, right: (String) -> Unit, wrong: (String) -> Unit) -> Unit,
) {
    var at by rememberSaveable(id) { mutableIntStateOf(0) }
    var solved by rememberSaveable(id, at) { mutableStateOf(false) }
    var missed by rememberSaveable(id, at) { mutableStateOf(false) }
    var helped by rememberSaveable(id, at) { mutableStateOf(false) }
    var note by rememberSaveable(id, at) { mutableStateOf("") }
    val last = at == count - 1
    LaunchedEffect(id, at, voice.ready) { if (!solved) voice.say(speak(at)) }
    Column(Modifier.fillMaxWidth().enters("$id $at"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(ask(at), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("${before + at + 1} of ${before + count}", style = MaterialTheme.typography.bodyMedium)
            if (voice.ready) OutlinedButton(onClick = { voice.say(speak(at)) }) { Text("🔊 Hear it") }
        }
        key(id, at) {
            one(at, solved, { say -> if (!missed) onResult(at, true, helped); solved = true; note = say; voice.say("Yes! $say") },
                { say -> if (!missed) onResult(at, false, helped); missed = true; note = say; voice.say("Good try! $say") })
        }
        if (solved) {
            MascotFeedback("${if (missed) "✔ That's it!" else "⭐ Yes!"} $note", cheer = true)
            PrimaryActionButton(if (last) "Next" else "Next one", { if (last) onNext() else at++ }, Modifier.fillMaxWidth())
        } else {
            if (note.isNotEmpty()) MascotFeedback("Good try! $note", thinking = true)
            TextButton(onClick = { if (!helped) { helped = true; onHint() } }) { Text("💡 Hint") }
            if (helped) Text(hint(at), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
    }
}

/** Two letters that make one sound, each with a word. Tap a word to hear it. */
@Composable
internal fun MeetTeams(teams: List<LetterTeam>, title: String, voice: LessonVoice, onNext: () -> Unit) {
    val told = "Sometimes two letters work together and make one sound."
    fun speak(slow: Boolean = false) = voice.say("$told ${teams.joinToString(" ") { "Listen: ${it.example.word}." }}", slow)
    LaunchedEffect(title, voice.ready) { speak() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text(told, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        teams.forEach { t ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).clickable(onClickLabel = "Hear the word") { voice.say(t.example.word, slow = true) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(t.letters, fontSize = 36.sp, fontWeight = FontWeight.Bold, color = LINE)
                Text(t.example.emoji, fontSize = 36.sp)
                androidx.compose.material3.Text(buildAnnotatedString {
                    t.example.parts.forEach { p -> if (p == t.letters) withStyle(SpanStyle(color = LINE, fontWeight = FontWeight.Bold)) { append(p) } else append(p) }
                }, fontSize = 36.sp)
            }
        }
        if (voice.ready) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { speak() }) { Text("🔊 Hear it again") }
            OutlinedButton(onClick = { speak(slow = true) }) { Text("🐢 Slowly") }
        }
        PrimaryActionButton("Next", onNext, Modifier.fillMaxWidth())
    }
}

/** The child lays blocks under a line until they are just as long. */
@Composable
internal fun LayBlocksCard(id: String, h: HandsOn, lengths: List<Int>, voice: LessonVoice, onHint: () -> Unit, onResult: (Int, Boolean, Boolean) -> Unit, onNext: () -> Unit) =
    Parts(id, lengths.size, { h.hint }, voice, onHint, onResult, onNext, { "How long is the line? Put blocks under it." }) { at, solved, right, wrong ->
        val n = lengths[at]
        var laid by rememberSaveable { mutableIntStateOf(0) }
        // Says how far the blocks reach, which is what a child who sees it can tell.
        val reach = if (laid < n) "do not reach the end yet" else if (laid == n) "reach just to the end" else "go past the end"
        LongLine(n, "A line to measure")
        BlockRow(laid, "$laid blocks. They $reach.")
        if (!solved) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { laid++ }, enabled = laid < HandsOnTasks.WIDE, modifier = Modifier.heightIn(min = 56.dp)) { Text("＋ a block", fontSize = 20.sp) }
                OutlinedButton(onClick = { laid-- }, enabled = laid > 0, modifier = Modifier.heightIn(min = 56.dp)) { Text("− take one off", fontSize = 20.sp) }
            }
            PrimaryActionButton("Check", {
                if (laid == n) right("The line is $n ${if (n == 1) "block" else "blocks"} long.")
                else wrong(if (laid < n) "There is still some line without a block." else "The blocks go past the end of the line.")
            }, Modifier.fillMaxWidth())
        }
    }

/** The child taps things from first to last. A right one gets its number, a wrong one can be tried again. */
@Composable
internal fun OrderCard(id: String, h: HandsOn, tasks: List<OrderTask>, voice: LessonVoice, onHint: () -> Unit, onResult: (Int, Boolean, Boolean) -> Unit, onNext: () -> Unit) =
    Parts(id, tasks.size, { h.hint }, voice, onHint, onResult, onNext, { tasks[it].ask }) { at, solved, right, wrong ->
        val t = tasks[at]
        var done by rememberSaveable { mutableIntStateOf(0) }
        t.right.indices.forEach { i ->
            val place = t.right.indexOf(i)
            val placed = place < done
            val name = t.things.getOrNull(i)?.word ?: "Line ${i + 1}, ${t.lengths[i]} blocks long"
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(16.dp)).background(if (placed) PICKED else Color.White)
                    .border(2.dp, Color(0xFFE0D6C8), RoundedCornerShape(16.dp))
                    .clickable(enabled = !solved && !placed) {
                        if (place == done) { done++; if (done == t.right.size) right("That is the right order.") else if (t.things.isNotEmpty()) voice.say(t.things[i].word) }
                        else wrong(if (done == 0) "Which one comes first?" else "Look at the ones that are left. Which one comes next?")
                    }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(if (placed) "${place + 1}" else "·", fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(28.dp))
                val thing = t.things.getOrNull(i)
                if (thing == null) LongLine(t.lengths[i], name, t.starts[i]) else { Text(thing.emoji, fontSize = 36.sp); Text(thing.word, fontSize = 22.sp) }
            }
        }
    }

/** The child marks every shape of one kind, whichever way it is turned. */
@Composable
internal fun TurnedCard(id: String, h: HandsOn, tasks: List<ShapeTask>, voice: LessonVoice, onHint: () -> Unit, onResult: (Int, Boolean, Boolean) -> Unit, onNext: () -> Unit) =
    Parts(id, tasks.size, { h.hint }, voice, onHint, onResult, onNext, { tasks[it].ask }) { at, solved, right, wrong ->
        val t = tasks[at]
        var picked by rememberSaveable { mutableStateOf(setOf<Int>()) }
        t.shapes.indices.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { i ->
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(if (i in picked) PICKED else Color.White)
                            .border(if (i in picked) 4.dp else 1.dp, if (i in picked) Color(0xFF2E7D32) else Color(0xFFE0D6C8), RoundedCornerShape(16.dp))
                            .toggleable(i in picked, enabled = !solved) { picked = if (it) picked + i else picked - i }
                            .semantics { contentDescription = "Shape ${i + 1}: ${t.shapes[i].spoken}" },
                        contentAlignment = Alignment.Center,
                    ) { ShapeView(t.shapes[i], Modifier.fillMaxSize().padding(10.dp)) }
                }
            }
        }
        if (!solved) PrimaryActionButton("Check", {
            val extra = picked - t.right
            if (picked == t.right) right("Turning a shape does not change what it is. ${t.target.rule}")
            else wrong("${t.target.rule} " + if (extra.isNotEmpty()) "One that you marked is different." else "There are more to find.")
        }, Modifier.fillMaxWidth())
    }

@Composable
private fun ShapeView(s: TurnedShape, modifier: Modifier) = Canvas(modifier) {
    val r = size.minDimension / 2 * s.size; val c = center
    val points: List<Offset> = when (s.kind) {
        ShapeKind.CIRCLE -> emptyList()
        ShapeKind.SQUARE -> (r * 0.7f).let { a -> listOf(Offset(-a, -a), Offset(a, -a), Offset(a, a), Offset(-a, a)) }
        ShapeKind.RECTANGLE -> (r * listOf(0.45f, 0.35f, 0.25f)[s.form]).let { b -> (r * 0.88f).let { a -> listOf(Offset(-a, -b), Offset(a, -b), Offset(a, b), Offset(-a, b)) } }
        ShapeKind.TRIANGLE -> when (s.form) {
            0 -> listOf(Offset(0f, -r), Offset(r * 0.87f, r * 0.5f), Offset(-r * 0.87f, r * 0.5f))
            1 -> listOf(Offset(0f, -r), Offset(r * 0.4f, r * 0.85f), Offset(-r * 0.4f, r * 0.85f))
            else -> listOf(Offset(-r * 0.8f, -r * 0.55f), Offset(r * 0.85f, r * 0.5f), Offset(-r * 0.8f, r * 0.5f))
        }
        ShapeKind.PENTAGON -> List(5) { i -> (Math.PI * 2 * i / 5 - Math.PI / 2).let { a -> Offset((cos(a) * r).toFloat(), (sin(a) * r).toFloat()) } }
    }
    if (points.isEmpty()) drawCircle(LINE, r * 0.85f) else rotate(s.turn.toFloat()) {
        drawPath(Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(c.x + p.x, c.y + p.y) else lineTo(c.x + p.x, c.y + p.y) }; close() }, LINE)
    }
}

/** Short questions one after another, each with a few answers. For clocks and for letters that work together. */
@Composable
internal fun ChoiceParts(id: String, tasks: List<Question>, hint: (Int) -> String, voice: LessonVoice, onHint: () -> Unit, onResult: (Int, Boolean, Boolean) -> Unit, before: Int = 0, onNext: () -> Unit) =
    Parts(id, tasks.size, hint, voice, onHint, onResult, onNext, { tasks[it].prompt }, { tasks[it].speak.ifBlank { tasks[it].prompt } }, before) { at, solved, right, wrong ->
        val q = tasks[at]
        var missed by rememberSaveable { mutableStateOf(setOf<Int>()) }
        q.figure?.let { FigureView(it, solved) }
        q.clock?.let { ClockFace(it, Modifier.size(200.dp)) }
        // A sentence below its picture is read, so it is smaller than a picture or a sum.
        if (q.kind == StepKind.QUIZ) q.stimulus.split("\n").let { l ->
            // A chart is the picture.
            if (q.figure == null) Text(l[0], fontSize = 72.sp, lineHeight = 84.sp)
            if (l.size > 1) Text(l[1], fontSize = 28.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        } else if (q.stimulus.isNotEmpty()) Text(q.stimulus, fontSize = 48.sp, lineHeight = 60.sp, textAlign = TextAlign.Center)
        fun pick(i: Int) { if (!solved && i !in missed) { if (i == q.answerIndex) right(q.praise) else { missed = missed + i; wrong(q.explanation) } } }
        SpeakAnswer("$id $at", q, voice, enabled = !solved, onPick = ::pick)
        Answers(q.options) { i, m ->
            AnswerButton(q.options[i], { pick(i) },
                enabled = !solved && i !in missed, right = solved && i == q.answerIndex, wrong = i in missed, modifier = m)
        }
    }

/** A clock with all twelve numbers. The short hand is thick and orange, the long hand thin and dark. */
@OptIn(ExperimentalTextApi::class)
@Composable
private fun ClockFace(t: ClockTime, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier.semantics { contentDescription = "A clock. ${t.spoken}" }) {
        val r = size.minDimension / 2; val c = center
        fun at(degrees: Float, far: Float) = Math.toRadians(degrees.toDouble()).let { a -> Offset(c.x + (sin(a) * far).toFloat(), c.y - (cos(a) * far).toFloat()) }
        drawCircle(Color.White, r); drawCircle(EDGE, r - 2.dp.toPx(), style = Stroke(4.dp.toPx()))
        for (n in 1..12) {
            val text = measurer.measure("$n", TextStyle(fontSize = (r * 0.2f).toSp(), color = EDGE, fontWeight = FontWeight.Bold))
            val p = at(n * 30f, r * 0.78f)
            drawText(text, topLeft = Offset(p.x - text.size.width / 2f, p.y - text.size.height / 2f))
        }
        drawLine(Color(0xFF37474F), c, at(t.longHand, r * 0.66f), 4.dp.toPx(), StrokeCap.Round)
        drawLine(Color(0xFFE65100), c, at(t.shortHand, r * 0.42f), 8.dp.toPx(), StrokeCap.Round)
        drawCircle(EDGE, 6.dp.toPx())
    }
}

/** The child moves the hands. They turn together, as on a real clock. */
@Composable
internal fun SetClockCard(id: String, h: HandsOn, tasks: List<ClockTime>, voice: LessonVoice, onHint: () -> Unit, onResult: (Int, Boolean, Boolean) -> Unit, onNext: () -> Unit) =
    Parts(id, tasks.size, { h.hint }, voice, onHint, onResult, onNext, { "Make the clock say ${tasks[it].label}." }) { at, solved, right, wrong ->
        val want = tasks[at]
        var now by rememberSaveable { mutableIntStateOf(0) }
        ClockFace(ClockTime(now), Modifier.size(200.dp))
        if (!solved) {
            @Composable
            fun Move(by: Int, text: String) = Button(onClick = { now = ClockTime(now).plus(by).quarters }, Modifier.heightIn(min = 56.dp)) { Text(text, fontSize = 18.sp) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Move(4, "＋ 1 hour")
                if (h.clock == 2) Move(2, "＋ half an hour")
                if (h.clock == 3) Move(1, "＋ quarter hour")
            }
            TextButton(onClick = { now = 0 }) { Text("Start again at 12") }
            PrimaryActionButton("Check", {
                if (now == want.quarters) right("${want.spoken} That is ${want.label}.") else wrong("Your clock says ${ClockTime(now).label}. Now make it say ${want.label}.")
            }, Modifier.fillMaxWidth())
        }
    }

@Composable
private fun Coin(n: Int, onClick: (() -> Unit)? = null) = Box(
    Modifier.size(if (n >= 5) 64.dp else 56.dp).clip(CircleShape).background(if (n == 10) Color(0xFFFFE082) else Color(0xFFCFD8DC)).border(3.dp, if (n == 10) Color(0xFFB0BEC5) else Color(0xFF90A4AE), CircleShape)
        .then(if (onClick != null) Modifier.clickable(onClickLabel = "Pay with this coin", onClick = onClick) else Modifier).semantics { contentDescription = "$n rupee coin" },
    contentAlignment = Alignment.Center,
) { Text("₹$n", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFF263238)) }

@Composable
private fun CoinRow(coins: List<Int>, onClick: ((Int) -> Unit)? = null) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
    coins.forEach { n -> Coin(n, onClick?.let { { it(n) } }) }
}

/** The child pays with coins. The sum is not shown before Check, because counting it is the task. Any coins that fit are right. */
@Composable
internal fun PayCard(id: String, h: HandsOn, tasks: List<Price>, voice: LessonVoice, onHint: () -> Unit, onResult: (Int, Boolean, Boolean) -> Unit, onNext: () -> Unit) =
    Parts(id, tasks.size, { h.hint }, voice, onHint, onResult, onNext, { tasks[it].ask }) { at, solved, right, wrong ->
        val p = tasks[at]
        var paid by rememberSaveable { mutableStateOf(listOf<Int>()) }
        Text("${p.thing.emoji}  ₹${p.rupees}", fontSize = 48.sp)
        if (p.given > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Text("You get", fontSize = 20.sp); CoinRow(if (p.given == 20) listOf(10, 10) else listOf(p.given)) }
        Column(Modifier.fillMaxWidth().heightIn(min = 90.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFFFF8E1)).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (paid.isEmpty()) "Your coins go here." else if (p.given > 0) "You give back:" else "You pay with:")
            paid.chunked(4).forEach { CoinRow(it) }
        }
        if (!solved) {
            Text(if (p.given > 0) "Tap a coin to give it back." else "Tap a coin to pay with it.", style = MaterialTheme.typography.bodyMedium)
            CoinRow(HandsOnTasks.COINS) { if (paid.size < 12) paid = paid + it }
            TextButton(onClick = { paid = paid.dropLast(1) }, enabled = paid.isNotEmpty()) { Text("Take one back") }
            PrimaryActionButton("Check", {
                val sum = paid.sum()
                if (sum == p.total && p.fewest && paid.size > HandsOnTasks.fewest(sum).size) wrong("That is the right amount. Now do it with fewer coins.")
                else if (sum == p.total) right(if (paid.size == 1) "One coin of $sum rupees is just right." else "${paid.joinToString(" + ")} = $sum. That is just right.")
                else wrong(if (sum < p.total) "Count your coins again. That is not enough yet." else "Count your coins again. That is too much.")
            }, Modifier.fillMaxWidth())
        }
    }
