package com.example.kidstracer.features.learning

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
import com.example.kidstracer.ui.MascotFeedback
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
    id: String, count: Int, hint: String, voice: LessonVoice, onHint: () -> Unit, onResult: (part: Int, right: Boolean, helped: Boolean) -> Unit, onNext: () -> Unit,
    ask: (Int) -> String, one: @Composable ColumnScope.(at: Int, solved: Boolean, right: (String) -> Unit, wrong: (String) -> Unit) -> Unit,
) {
    var at by rememberSaveable(id) { mutableIntStateOf(0) }
    var solved by rememberSaveable(id, at) { mutableStateOf(false) }
    var missed by rememberSaveable(id, at) { mutableStateOf(false) }
    var helped by rememberSaveable(id, at) { mutableStateOf(false) }
    var note by rememberSaveable(id, at) { mutableStateOf("") }
    val last = at == count - 1
    LaunchedEffect(id, at, voice.ready) { if (!solved) voice.say(ask(at)) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(ask(at), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text("${at + 1} of $count", style = MaterialTheme.typography.bodyMedium)
        if (voice.ready) OutlinedButton(onClick = { voice.say(ask(at)) }) { Text("🔊 Hear it") }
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
            if (helped) Text(hint, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
    }
}

/** The child lays blocks under a line until they are just as long. */
@Composable
internal fun LayBlocksCard(id: String, h: HandsOn, lengths: List<Int>, voice: LessonVoice, onHint: () -> Unit, onResult: (Int, Boolean, Boolean) -> Unit, onNext: () -> Unit) =
    Parts(id, lengths.size, h.hint, voice, onHint, onResult, onNext, { "How long is the line? Put blocks under it." }) { at, solved, right, wrong ->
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
    Parts(id, tasks.size, h.hint, voice, onHint, onResult, onNext, { tasks[it].ask }) { at, solved, right, wrong ->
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
    Parts(id, tasks.size, h.hint, voice, onHint, onResult, onNext, { tasks[it].ask }) { at, solved, right, wrong ->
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
