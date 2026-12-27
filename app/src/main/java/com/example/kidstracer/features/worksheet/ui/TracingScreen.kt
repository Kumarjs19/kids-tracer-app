package com.example.kidstracer.features.worksheet.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import com.example.kidstracer.features.worksheet.data.Glyph
import com.example.kidstracer.features.worksheet.data.GlyphLibrary
import com.example.kidstracer.features.worksheet.data.PathSink
import com.example.kidstracer.features.worksheet.data.StrokePath
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.SheetPlanner
import com.example.kidstracer.features.worksheet.engine.StrokeProgress

private class ComposePathSink(private val p: Path) : PathSink {
    override fun moveTo(x: Float, y: Float) = p.moveTo(x, y)
    override fun lineTo(x: Float, y: Float) = p.lineTo(x, y)
    override fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) = p.cubicTo(x1, y1, x2, y2, x3, y3)
}

/**
 * Child traces each item the number of times the parent/teacher chose ([AssignmentSpec.repeats]).
 * Strokes must be drawn in order and direction. A "Skip" button means a child is never stuck.
 */
@Composable
fun TracingScreen(spec: AssignmentSpec, library: GlyphLibrary, onBack: () -> Unit) {
    val context = LocalContext.current
    val progressRepo = remember { ProgressRepository(SharedPrefsStore(context)) }
    val items = remember(spec, library) { SheetPlanner(library).plan(spec).items }
    val rounds = spec.repeats.coerceIn(1, 10)
    var itemIdx by rememberSaveable { mutableIntStateOf(0) }
    var round by rememberSaveable { mutableIntStateOf(1) }
    var charIdx by rememberSaveable { mutableIntStateOf(0) }
    var finished by rememberSaveable { mutableStateOf(false) }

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

    fun advance(skipped: Boolean) {
        if (!lastChar) { charIdx++; return }
        // One full round of this item finished (or skipped to the end of it).
        if (!skipped) progressRepo.record(Activity.TRACE, item, 1, 1)
        charIdx = 0
        if (!lastRound) { round++; return }
        round = 1
        if (!lastItem) itemIdx++ else finished = true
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
            buildString { item.forEachIndexed { i, c -> append(if (i == charIdx) "[$c]" else "$c"); append(' ') } },
            style = MaterialTheme.typography.headlineMedium,
        )
        Text("Round $round of $rounds", style = MaterialTheme.typography.titleMedium)
        library.cueFor(item[0]).takeIf { item.length <= 2 }?.let {
            Text("${item[0].uppercaseChar()} for $it", style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(8.dp))

        // `key` gives every letter/round a fresh tracker.
        key(itemIdx, round, charIdx) {
            var done by remember { mutableStateOf(false) }
            GlyphTraceBox(glyph, library, onComplete = { done = true })
            Spacer(Modifier.height(12.dp))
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
            AlertDialog(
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
private fun GlyphTraceBox(glyph: Glyph, library: GlyphLibrary, onComplete: () -> Unit) {
    val progress = remember(glyph) { StrokeProgress(glyph) }
    var tick by remember(glyph) { mutableIntStateOf(0) }
    var finger by remember(glyph) { mutableStateOf<List<Offset>>(emptyList()) }
    val m = library.metrics

    Canvas(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .background(Color.White)
            .pointerInput(glyph) {
                // Stroke units -> pixels: the 100x100 box fills the canvas.
                detectDragGestures(
                    onDragStart = { finger = emptyList(); progress.beginDrag() },
                    onDragEnd = { progress.beginDrag() },
                    onDragCancel = { progress.beginDrag() },
                    onDrag = { change, _ ->
                        val k = size.width / 100f
                        val ux = change.position.x / k - glyphOffsetX(glyph)
                        val uy = change.position.y / k
                        finger = finger + change.position
                        if (progress.drag(ux, uy)) tick++
                        if (progress.isComplete) onComplete()
                    },
                )
            },
    ) {
        tick.let { }
        val k = size.width / 100f
        fun y(u: Float) = u * k
        // Four-line ruling.
        drawLine(Color(0xFFE57373), Offset(0f, y(m.top)), Offset(size.width, y(m.top)), 1.5f)
        drawLine(Color(0xFF64B5F6), Offset(0f, y(m.mid)), Offset(size.width, y(m.mid)), 1.5f)
        drawLine(Color(0xFF1E88E5), Offset(0f, y(m.baseline)), Offset(size.width, y(m.baseline)), 3f)
        drawLine(Color(0xFFE57373), Offset(0f, y(m.descender)), Offset(size.width, y(m.descender)), 1.5f)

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
            drawPath(p, Color(0x661E88E5), style = Stroke(width = 4f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Centres the glyph's ink horizontally in the 100-unit box. */
private fun glyphOffsetX(g: Glyph): Float = (100f - (g.maxX - g.minX)) / 2f - g.minX
