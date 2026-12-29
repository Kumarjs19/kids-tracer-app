package com.example.kidstracer.features.worksheet.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.features.sketch.SketchStroke
import com.example.kidstracer.features.worksheet.data.GlyphLibrary
import com.example.kidstracer.features.worksheet.data.Metrics
import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.data.StrokePath
import com.example.kidstracer.features.worksheet.engine.LineSheet
import com.example.kidstracer.features.worksheet.engine.SavedWork
import com.example.kidstracer.features.worksheet.engine.StrokeProgress
import com.example.kidstracer.features.worksheet.engine.WritingStep
import com.example.kidstracer.ui.KidsColors
import com.example.kidstracer.ui.PageAndSide
import com.example.kidstracer.ui.PrimaryActionButton
import com.example.kidstracer.ui.Text
import org.json.JSONArray

private val GREY = Color(0xFFBDBDBD)
private val GREEN = Color(0xFF43A047)
private val RED = Color(0xFFD32F2F)
private const val BLUE_INK = 0xFF1565C0L
/** A child's own sentence has as much room as this one. */
private const val OWN_ROOM = "My dog can run and play."
/** A finger on a line hides more of a letter than in the big box. */
private const val LINE_TOLERANCE = 14f

private enum class LinePart { TRACE, WRITE, LOOK }

/**
 * Writing on ruled lines. A sentence is first followed stroke by stroke over the grey letters, and then written underneath without them.
 * Words "on your own" are written first and seen afterwards. That second part is not marked: the child compares it with the model.
 */
@Composable
fun LineWritingScreen(step: WritingStep, library: GlyphLibrary, onSay: (String) -> Unit, onBack: () -> Unit, onDone: (List<SketchStroke>) -> Unit) {
    val kind = step.kind
    var part by rememberSaveable(step.id) { mutableStateOf(if (kind == WritingStep.Kind.LINES) LinePart.TRACE else LinePart.WRITE) }
    var strokesDone by rememberSaveable(step.id) { mutableIntStateOf(0) }
    // The child's own lines as text, so that turning the phone does not lose them. They are kept in stroke units.
    var ink by rememberSaveable(step.id) { mutableStateOf("") }
    val lines = remember(ink) { if (ink.isEmpty()) emptyList() else runCatching { SavedWork.decodePages(JSONArray(ink)).first() }.getOrDefault(emptyList()) }
    fun keep(l: List<SketchStroke>) { ink = if (l.isEmpty()) "" else SavedWork.encodePages(listOf(l)).toString() }
    val letter = step.input.length == 1
    val task = when {
        part == LinePart.TRACE -> "Follow the grey letters. Start at the red dot."
        part == LinePart.LOOK -> if (kind == WritingStep.Kind.OWN) "Read your sentence to a grown-up." else "Look at both. Are they the same?"
        kind == WritingStep.Kind.LINES -> "Now write it yourself. Leave a space between the words."
        kind == WritingStep.Kind.OWN -> "Write your own sentence about the picture."
        letter -> "Write the first letter of ${library.cueFor(step.input[0])?.lowercase() ?: step.input}. Write it small."
        else -> "Write the word for the picture."
    }
    // The word itself is said, never shown, before it is written.
    LaunchedEffect(step.id, part) { onSay(if (part == LinePart.WRITE && kind == WritingStep.Kind.ALONE && !letter) "Write the word ${step.input}." else if (part == LinePart.TRACE) "${step.input} Follow the grey letters." else task) }
    BackHandler { onBack() }
    val head: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Text(task, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            if (step.picture.isNotEmpty()) Text(step.picture, fontSize = 44.sp)
        }
    }
    val model: @Composable () -> Unit = {
        if (part == LinePart.LOOK && kind != WritingStep.Kind.OWN || part == LinePart.WRITE && kind == WritingStep.Kind.LINES) Model(step.input, library)
    }
    val page: @Composable (Modifier) -> Unit = { m ->
        BoxWithConstraints(m.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            val w = maxWidth.value; val h = maxHeight.value
            val sheet = remember(step.id, w, h) { LineSheet.of(if (kind == WritingStep.Kind.OWN) OWN_ROOM else step.input, library, w, h, 1.5f, .5f) }
            if (sheet != null) key(step.id, part, w) {
                val progress = remember { StrokeProgress(sheet.whole, LINE_TOLERANCE).also { it.resumeAt(strokesDone) } }
                Page(sheet, library.metrics, progress.takeIf { part == LinePart.TRACE }, lines, enabled = part != LinePart.LOOK, onInk = { keep(lines + it) }) { n ->
                    strokesDone = n
                    if (n >= sheet.whole.strokes.size) part = LinePart.WRITE
                }
            }
        }
    }
    val buttons: @Composable () -> Unit = {
        if (part == LinePart.WRITE) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { keep(lines.dropLast(1)) }, enabled = lines.isNotEmpty(), modifier = Modifier.heightIn(min = 48.dp)) { Text("↶ Undo") }
            OutlinedButton(onClick = { keep(emptyList()) }, enabled = lines.isNotEmpty(), modifier = Modifier.heightIn(min = 48.dp)) { Text("⌫ Erase") }
        }
        when (part) {
            LinePart.TRACE -> TextButton(onClick = { part = LinePart.WRITE }) { Text("Skip tracing ›") }
            LinePart.WRITE -> PrimaryActionButton("I'm done", { part = LinePart.LOOK }, Modifier.fillMaxWidth(), enabled = lines.isNotEmpty())
            LinePart.LOOK -> {
                Text(if (kind == WritingStep.Kind.OWN) "A big letter first. A space between the words. A full stop at the end." else if (letter) "Does it stand on the blue line?" else "Do the letters stand on the blue line?" + if (' ' in step.input) " Is there a space between the words?" else "", textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
                PrimaryActionButton("👍  Yes, finished", { onDone(lines) }, Modifier.fillMaxWidth())
                OutlinedButton(onClick = { ink = ""; part = LinePart.WRITE }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Write it once more") }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Sideways everything but the lines moves to the side, because height is what is missing there.
        if (maxHeight < 480.dp && maxWidth > maxHeight) PageAndSide(
            page = { Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) { model(); page(Modifier.weight(1f)) } },
            side = {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) { head() }
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) { buttons() }
            },
        )
        else Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            head(); model(); page(Modifier.weight(1f)); buttons()
        }
    }
}

/** The ruled page. With [progress] the grey letters are followed; without it the finger writes freely. */
@Composable
private fun Page(sheet: LineSheet, m: Metrics, progress: StrokeProgress?, lines: List<SketchStroke>, enabled: Boolean, onInk: (SketchStroke) -> Unit, onStrokes: (Int) -> Unit) {
    var now by remember { mutableStateOf(listOf<Pt>()) }
    val traced = remember { mutableStateListOf<List<Pt>>() }
    var tick by remember { mutableIntStateOf(0) }
    val write by rememberUpdatedState(onInk)
    val count by rememberUpdatedState(onStrokes)
    Canvas(
        Modifier.width((sheet.wide * sheet.unit).dp).height((sheet.high * sheet.unit).dp).clip(RoundedCornerShape(16.dp)).background(Color.White).border(2.dp, KidsColors.whiteEdge, RoundedCornerShape(16.dp))
            .semantics { contentDescription = "Lines to write on" }
            .pointerInput(sheet, progress, enabled) {
                if (!enabled) return@pointerInput
                val k = size.width / sheet.wide
                fun pt(o: Offset) = Pt(o.x / k, o.y / k)
                var wrong = 0; var before = 0
                fun ended(line: List<Pt>) {
                    if (progress == null) { if (line.isNotEmpty()) write(SketchStroke(if (line.size == 1) line + Pt(line[0].x + 1f, line[0].y) else line, BLUE_INK, 6f)) }
                    else {
                        progress.beginDrag()
                        if (progress.wrongWays + progress.scribbles == wrong || progress.strokeIndex > before) traced += line
                        count(progress.strokeIndex)
                    }
                    now = emptyList(); tick++
                }
                detectDrawOrPinch(
                    onDrawStart = { o -> now = listOf(pt(o)); progress?.run { beginDrag(); wrong = wrongWays + scribbles; before = strokeIndex } },
                    onDraw = { o -> pt(o).let { p -> now = now + p; if (progress?.drag(p.x, p.y) == true) tick++ } },
                    onDrawEnd = { ended(now) }, onDrawCancel = { now = emptyList() }, onPinch = { _, _, _ -> },
                    onTap = { o ->
                        val p = pt(o)
                        if (progress == null) ended(listOf(p)) else if (progress.tap(p.x, p.y)) { traced += listOf(p, Pt(p.x + 1f, p.y)); count(progress.strokeIndex); tick++ }
                    },
                )
            },
    ) {
        tick.let { }
        val k = size.width / sheet.wide
        for (r in 0 until sheet.rows) rule(m, sheet.top(r), k)
        if (progress != null) {
            letters(sheet, k, 9f) { if (it < progress.strokeIndex) GREEN else GREY }
            if (!progress.isComplete) {
                val st = sheet.whole.strokes[progress.strokeIndex]
                drawCircle(RED, 5.5f * k, Offset(st.start.x * k, st.start.y * k))
                StrokePath.ahead(st.polyline, st.start, 17f)?.let { (tip, way) ->
                    val long = if (progress.wrongWay) 9f else 7f
                    fun at(along: Float, aside: Float) = Offset((tip.x + way.x * along - way.y * aside) * k, (tip.y + way.y * along + way.x * aside) * k)
                    val head = Path().apply { at(long, 0f).let { moveTo(it.x, it.y) }; at(-long * .6f, long * .75f).let { lineTo(it.x, it.y) }; at(-long * .6f, -long * .75f).let { lineTo(it.x, it.y) }; close() }
                    drawPath(head, Color.White, style = Stroke(2.4f * k, join = StrokeJoin.Round)); drawPath(head, RED)
                }
            }
        }
        (if (progress != null) traced.toList() else lines.map { it.points }).plusElement(now).forEach { inkLine(it, k, if (progress != null) 4f else 6f) }
    }
}

/** What there is to write, small and dark, with the letters of the app. */
@Composable
internal fun Model(text: String, library: GlyphLibrary, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    val w = maxWidth.value
    val sheet = remember(text, w) { LineSheet.of(text, library, w, 76f, .62f, .3f) } ?: return@BoxWithConstraints
    Canvas(Modifier.width((sheet.wide * sheet.unit).dp).height((sheet.high * sheet.unit).dp).semantics { contentDescription = text }) {
        val k = size.width / sheet.wide
        for (r in 0 until sheet.rows) drawLine(Color(0xFF1E88E5), Offset(0f, (sheet.top(r) + library.metrics.baseline) * k), Offset(size.width, (sheet.top(r) + library.metrics.baseline) * k), 1.5f)
        letters(sheet, k, 6f) { KidsColors.slate }
    }
}

/** Writing that was kept, only to look at. */
@Composable
internal fun KeptInk(ink: List<SketchStroke>, library: GlyphLibrary, modifier: Modifier = Modifier) {
    val wide = remember(ink) { maxOf(150f, ink.maxOfOrNull { s -> s.points.maxOf { it.x } } ?: 0f) + 12f }
    val rows = remember(ink) { ((ink.maxOfOrNull { s -> s.points.maxOf { it.y } } ?: 0f) / LineSheet.ROW).toInt() + 1 }
    Canvas(modifier.fillMaxWidth().aspectRatio(wide / (LineSheet.EDGE + rows * LineSheet.ROW)).clip(RoundedCornerShape(12.dp)).background(Color.White)) {
        val k = size.width / wide
        for (r in 0 until rows) rule(library.metrics, LineSheet.EDGE + r * LineSheet.ROW, k)
        ink.forEach { inkLine(it.points, k, 6f) }
    }
}

private fun DrawScope.rule(m: Metrics, top: Float, k: Float) {
    fun line(y: Float, c: Color, w: Float, dash: PathEffect? = null) = drawLine(c, Offset(0f, (top + y) * k), Offset(size.width, (top + y) * k), w, pathEffect = dash)
    line(m.top, Color(0xFFE57373), 1.5f); line(m.mid, Color(0xFF64B5F6), 1.5f, PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
    line(m.baseline, Color(0xFF1E88E5), 3.5f); line(m.descender, Color(0xFFE57373), 1.5f)
}

private fun DrawScope.letters(sheet: LineSheet, k: Float, width: Float, color: (Int) -> Color) = sheet.whole.strokes.forEachIndexed { i, st ->
    val p = Path(); StrokePath.emit(st.segments, ComposePathSink(p), k, k, 0f, 0f)
    drawPath(p, color(i), style = Stroke(width * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.inkLine(l: List<Pt>, k: Float, width: Float) {
    if (l.size > 1) drawPath(smooth(l.map { Offset(it.x * k, it.y * k) }), Color(BLUE_INK), style = Stroke(width * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
