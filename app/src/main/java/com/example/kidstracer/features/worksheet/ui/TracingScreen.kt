package com.example.kidstracer.features.worksheet.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import com.example.kidstracer.features.worksheet.engine.SavedWork
import com.example.kidstracer.features.worksheet.engine.TracePosition
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalContext
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.Activity
import com.example.kidstracer.features.progress.ProgressRepository
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.features.worksheet.data.PictureCues
import com.example.kidstracer.features.worksheet.engine.Ruling
import androidx.compose.runtime.snapshots.SnapshotStateList
import com.example.kidstracer.features.accounts.CharResult
import com.example.kidstracer.features.accounts.ClassRepository
import com.example.kidstracer.features.accounts.ItemResult
import com.example.kidstracer.features.feedback.AttemptRecorder
import com.example.kidstracer.features.feedback.StrokeAnalyzer
import com.example.kidstracer.features.feedback.TraceAttempt
import com.example.kidstracer.features.worksheet.data.Glyph
import com.example.kidstracer.features.worksheet.data.GlyphLibrary
import com.example.kidstracer.features.worksheet.data.PathSink
import com.example.kidstracer.features.worksheet.data.StrokePath
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.SheetPlanner
import com.example.kidstracer.features.worksheet.engine.StrokeProgress

internal class ComposePathSink(private val p: Path) : PathSink {
    override fun moveTo(x: Float, y: Float) = p.moveTo(x, y)
    override fun lineTo(x: Float, y: Float) = p.lineTo(x, y)
    override fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) = p.cubicTo(x1, y1, x2, y2, x3, y3)
}

/**
 * Child traces each item the number of times the parent/teacher chose ([AssignmentSpec.repeats]).
 * Strokes must be drawn in order and direction. "Undo" takes back the last stroke, "Erase" clears
 * the letter, and "Skip" means a child is never stuck.
 *
 * With [onSubmit] set (a teacher's assignment) the finger paths of every letter are checked by
 * [StrokeAnalyzer] and handed over when the child taps "Submit to teacher".
 */
private val INK_COLORS = listOf(Color(0xFF1565C0), Color(0xFFD32F2F), Color(0xFF2E7D32), Color(0xFF6A1B9A))

@Composable
fun TracingScreen(
    spec: AssignmentSpec,
    library: GlyphLibrary,
    onBack: () -> Unit,
    onSubmit: ((List<ItemResult>) -> Unit)? = null,
    /** False inside guided lessons, which keep their own record and should not show up as "saved work". */
    saveProgress: Boolean = true,
) {
    val context = LocalContext.current
    val progressRepo = remember { ProgressRepository(SharedPrefsStore(context)) }
    val items = remember(spec, library) { SheetPlanner(library).plan(spec).items }
    val rounds = spec.repeats.coerceIn(1, 10)
    var finished by rememberSaveable { mutableStateOf(false) }
    val learner = remember { progressRepo.current().id }
    val saver = remember { SavedWork(SharedPrefsStore(context)) }
    // Stopped half way last time? Pick up at the same letter.
    val resume = remember(spec, library) {
        if (!saveProgress) null else saver.loadPosition(learner, spec)?.takeIf { it.item in items.indices && it.char in items[it.item].indices && it.round in 1..rounds }
    }
    var itemIdx by rememberSaveable { mutableIntStateOf(resume?.item ?: 0) }
    var round by rememberSaveable { mutableIntStateOf(resume?.round ?: 1) }
    var charIdx by rememberSaveable { mutableIntStateOf(resume?.char ?: 0) }
    var ink by remember { mutableStateOf(INK_COLORS[0]) }
    LaunchedEffect(itemIdx, round, charIdx, finished) {
        if (!saveProgress) Unit
        else if (finished) saver.clear(learner, spec) else saver.savePosition(learner, spec, TracePosition(itemIdx, round, charIdx))
    }
    val recorder = remember { AttemptRecorder() }
    val results = remember { mutableMapOf<String, CharResult>() }

    if (items.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Text("Nothing to trace yet.")
        }
        return
    }
    val item = items[itemIdx.coerceIn(0, items.lastIndex)]
    val glyph = library.glyph(item[charIdx.coerceIn(0, item.lastIndex)])!!
    val lastChar = charIdx >= item.length - 1
    val lastRound = round >= rounds
    val lastItem = itemIdx >= items.lastIndex

    fun keepResult(skipped: Boolean) {
        val drags = recorder.drags()
        val fb = StrokeAnalyzer.analyze(glyph, TraceAttempt(glyph.ch, drags, !skipped, recorder.elapsedMs()))
        val key = "$itemIdx:$charIdx"
        val mine = ClassRepository.charResult(fb, drags)
        val old = results[key]
        // The best round counts, so practising more can only help.
        if (old == null || mine.score >= old.score) results[key] = mine
        recorder.clear()
    }

    fun advance(skipped: Boolean) {
        keepResult(skipped)
        if (!lastChar) { charIdx++; return }
        // One full round of this item finished (or skipped to the end of it).
        if (!skipped) progressRepo.record(Activity.TRACE, item, 1, 1)
        charIdx = 0
        if (!lastRound) { round++; return }
        round = 1
        if (!lastItem) itemIdx++ else finished = true
    }

    fun itemResults(): List<ItemResult> = items.mapIndexed { i, text ->
        ItemResult(text, text.indices.mapNotNull { c -> results["$i:$c"] })
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Spacer(Modifier.weight(1f))
            Text("Item ${itemIdx + 1} of ${items.size}")
        }
        Text(
            buildString { item.forEachIndexed { i, c -> val t = library.label(c); append(if (i == charIdx) "[$t]" else t); append(' ') } },
            style = MaterialTheme.typography.headlineMedium,
        )
        Text("Round $round of $rounds", style = MaterialTheme.typography.titleMedium)
        if (resume != null) Text("Carrying on where you stopped.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF2E7D32))
        library.cueFor(item[0]).takeIf { item.length <= 2 }?.let {
            PictureCues.emoji(library.plain(item[0]))?.takeIf { e -> EmojiSupport.canDraw(e) }?.let { e -> Text(e, fontSize = 44.sp) }
            Text("${library.plain(item[0]).uppercaseChar()} for $it", style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(8.dp))

        // `key` gives every letter/round a fresh tracker.
        key(itemIdx, round, charIdx) {
            val progress = remember { StrokeProgress(glyph) }
            val finger = remember { mutableStateListOf<Offset>() }
            var tick by remember { mutableIntStateOf(0) }
            val done = tick >= 0 && progress.isComplete
            // Tools sit above the page, where they cannot be missed.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = {
                    if (progress.undo()) { recorder.discardLast(); finger.clear(); tick++ }
                }, modifier = Modifier.weight(1f)) { Text("↶ Undo") }
                OutlinedButton(onClick = {
                    progress.reset(); recorder.clear(); finger.clear(); tick++
                }, modifier = Modifier.weight(1f)) { Text("⌫ Erase") }
                INK_COLORS.forEach { c ->
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(c)
                            .border(if (c == ink) 4.dp else 1.dp, if (c == ink) Color.Black else Color.Gray, CircleShape)
                            .clickable { ink = c },
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            GlyphTraceBox(glyph, library, spec.ruling, progress, recorder, finger, tick, ink) { tick++ }
            Spacer(Modifier.height(8.dp))
            if (done) {
                Text("⭐ Well done!", style = MaterialTheme.typography.titleLarge)
                Button(
                    onClick = { advance(skipped = false) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(if (lastChar && lastRound && lastItem) "Finish" else "Next") }
            } else {
                TextButton(onClick = { advance(skipped = true) }) { Text("Skip this one ›") }
            }
        }
        if (finished) {
            if (onSubmit != null) {
                AlertDialog(
                    onDismissRequest = {},
                    confirmButton = { TextButton(onClick = { onSubmit(itemResults()) }) { Text("Submit to teacher") } },
                    dismissButton = { TextButton(onClick = onBack) { Text("Not now") } },
                    title = { Text("All finished! 🎉") },
                    text = { Text("You traced ${items.size} item(s). Send your work to your teacher to see how you did.") },
                )
            } else AlertDialog(
                onDismissRequest = onBack,
                confirmButton = { TextButton(onClick = onBack) { Text("Done") } },
                dismissButton = {
                    TextButton(onClick = { SheetPrintAdapter.print(context, spec, library) }) { Text("Print worksheet") }
                },
                title = { Text("All finished! 🎉") },
                text = { Text("You traced ${items.size} item(s), $rounds time(s) each. Print the worksheet to practise on paper.") },
            )
        }
    }
}

@Composable
private fun GlyphTraceBox(
    glyph: Glyph,
    library: GlyphLibrary,
    ruling: Ruling,
    progress: StrokeProgress,
    recorder: AttemptRecorder,
    finger: SnapshotStateList<Offset>,
    tick: Int,
    ink: Color,
    onChanged: () -> Unit,
) {
    val m = library.metrics

    Canvas(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .background(Color.White)
            .pointerInput(glyph, progress) {
                // Stroke units -> pixels: the 100x100 box fills the canvas.
                detectDragGestures(
                    onDragStart = { finger.clear(); progress.beginDrag(); recorder.begin() },
                    onDragEnd = { progress.beginDrag(); recorder.end() },
                    onDragCancel = { progress.beginDrag(); recorder.end() },
                    onDrag = { change, _ ->
                        val k = size.width / 100f
                        val ux = change.position.x / k - glyphOffsetX(glyph)
                        val uy = change.position.y / k
                        finger.add(change.position)
                        recorder.add(ux, uy)
                        if (progress.drag(ux, uy)) onChanged()
                    },
                )
            },
    ) {
        tick.let { }
        val k = size.width / 100f
        fun y(u: Float) = u * k
        // Guide lines for the chosen ruling.
        if (ruling.grid) {
            val cell = (m.baseline - m.top) / 4f
            var gx = 0f
            while (gx <= 100f) { drawLine(Color(0xFFB3D4F5), Offset(gx * k, y(m.top)), Offset(gx * k, y(m.baseline)), 1f); gx += cell }
            for (n in 1..3) drawLine(Color(0xFFB3D4F5), Offset(0f, y(m.top + n * cell)), Offset(size.width, y(m.top + n * cell)), 1f)
        }
        if (ruling.top) drawLine(Color(0xFFE57373), Offset(0f, y(m.top)), Offset(size.width, y(m.top)), 1.5f)
        if (ruling.mid) drawLine(Color(0xFF64B5F6), Offset(0f, y(m.mid)), Offset(size.width, y(m.mid)), 1.5f)
        if (ruling.base) drawLine(Color(0xFF1E88E5), Offset(0f, y(m.baseline)), Offset(size.width, y(m.baseline)), 3f)
        if (ruling.descender) drawLine(Color(0xFFE57373), Offset(0f, y(m.descender)), Offset(size.width, y(m.descender)), 1.5f)

        val ox = glyphOffsetX(glyph) * k
        glyph.strokes.forEachIndexed { i, st ->
            val p = Path()
            StrokePath.emit(st.segments, ComposePathSink(p), k, k, ox, 0f)
            val color = when {
                i < progress.strokeIndex -> Color(0xFF43A047)
                else -> Color(0xFFBDBDBD)
            }
            drawPath(p, color, style = Stroke(width = 9f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        if (!progress.isComplete) {
            val st = glyph.strokes[progress.strokeIndex]
            drawCircle(Color(0xFFD32F2F), radius = 5f * k, center = Offset(ox + st.start.x * k, st.start.y * k))
        }
        if (finger.size > 1) {
            val p = Path().apply { moveTo(finger[0].x, finger[0].y); finger.drop(1).forEach { lineTo(it.x, it.y) } }
            drawPath(p, ink.copy(alpha = 0.75f), style = Stroke(width = 4f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Centres the glyph's ink horizontally in the 100-unit box. */
internal fun glyphOffsetX(g: Glyph): Float = (100f - (g.maxX - g.minX)) / 2f - g.minX
