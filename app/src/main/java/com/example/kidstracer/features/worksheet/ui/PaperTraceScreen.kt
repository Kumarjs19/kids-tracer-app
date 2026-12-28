@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.kidstracer.features.worksheet.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.worksheet.engine.SavedWork
import com.example.kidstracer.features.sketch.Sketch
import com.example.kidstracer.features.worksheet.data.GlyphLibrary
import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.SheetPlanner

private val PAPER_COLORS = listOf(0xFF1565C0L, 0xFFD32F2FL, 0xFF2E7D32L, 0xFF212121L)

/**
 * The whole printed worksheet on screen. Write or trace straight onto the page with a finger:
 * grey letters, blank rows, lines, pictures - exactly as printed. Switch to "Move" to pinch-zoom
 * and slide the page, then back to "Pen". Each page keeps its own writing, with undo and eraser.
 */
@Composable
fun PaperTraceScreen(spec: AssignmentSpec, library: GlyphLibrary, onBack: () -> Unit) {
    val context = LocalContext.current
    val learner = remember { ProgressRepository(SharedPrefsStore(context)).current().id }
    val saver = remember { SavedWork(SharedPrefsStore(context)) }
    val plan = remember(spec, library) { SheetPlanner(library).plan(spec) }
    val renderer = remember(library) { SheetRenderer(library) }
    // Writing from an earlier visit comes back automatically.
    val sketches = remember(plan) {
        val saved = saver.loadPaper(learner, spec)
        List(plan.pages.size) { i -> Sketch().also { sk -> saved?.getOrNull(i)?.let { sk.load(it) } } }
    }
    var savedMsg by remember { mutableStateOf(if (saver.loadPaper(learner, spec) != null) "Continuing your saved work" else "") }
    fun persist() {
        saver.savePaper(learner, spec, sketches.map { it.strokes })
        savedMsg = "Saved ✓"
    }
    DisposableEffect(plan) { onDispose { saver.savePaper(learner, spec, sketches.map { it.strokes }) } }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }
    var pen by remember { mutableStateOf(true) }
    var erasing by remember { mutableStateOf(false) }
    var color by remember { mutableStateOf(PAPER_COLORS[0]) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }

    val pageIdx = page.coerceIn(0, plan.pages.size - 1)
    val sketch = sketches[pageIdx]

    Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { persist(); onBack() }) { Text("‹ Back") }
            Text("Worksheet", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(enabled = pageIdx > 0, onClick = { page = pageIdx - 1 }) { Text("‹") }
            Text("Page ${pageIdx + 1}/${plan.pages.size}")
            TextButton(enabled = pageIdx < plan.pages.size - 1, onClick = { page = pageIdx + 1 }) { Text("›") }
        }
        // Everything a child needs is on screen at once: nothing hides off to the side.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = pen && !erasing, onClick = { pen = true; erasing = false }, label = { Text("✏ Pen") }, modifier = Modifier.weight(1f))
            FilterChip(selected = pen && erasing, onClick = { pen = true; erasing = true }, label = { Text("⌫ Rub") }, modifier = Modifier.weight(1f))
            FilterChip(selected = !pen, onClick = { pen = false }, label = { Text("✋ Zoom") }, modifier = Modifier.weight(1f))
            Button(enabled = sketch.canUndo, onClick = { sketch.undo(); tick++; persist() }, modifier = Modifier.weight(1f)) { Text("↶ Undo") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            PAPER_COLORS.forEach { c ->
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(Color(c))
                        .border(if (c == color && pen && !erasing) 4.dp else 1.dp, if (c == color && pen && !erasing) Color.Black else Color.Gray, CircleShape)
                        .clickable { color = c; pen = true; erasing = false },
                )
            }
            OutlinedButton(onClick = { persist() }) { Text("💾 Save") }
            OutlinedButton(onClick = { sketch.clear(); tick++; persist() }) { Text("Clear") }
            OutlinedButton(onClick = { zoom = 1f; panX = 0f; panY = 0f }) { Text("Fit") }
        }
        if (savedMsg.isNotEmpty()) Text(savedMsg, style = MaterialTheme.typography.bodySmall, color = Color(0xFF2E7D32))

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().border(1.dp, Color.LightGray)) {
            val wPx = constraints.maxWidth.toFloat()
            val hPx = constraints.maxHeight.toFloat()
            val fit = minOf(wPx / plan.pageWidth, hPx / plan.pageHeight)
            val s = fit * zoom
            // Keep the page on screen: centred when smaller than the view, otherwise no gaps at the edges.
            fun clampPan(p: Float, view: Float, content: Float) =
                if (content <= view) (view - content) / 2f else p.coerceIn(view - content, 0f)
            val ox = clampPan(panX, wPx, plan.pageWidth * s)
            val oy = clampPan(panY, hPx, plan.pageHeight * s)
            // The gesture handlers must not restart while a pinch is in progress, so they read the latest
            // view through this holder instead of using ox/oy/s as restart keys.
            val view by rememberUpdatedState(floatArrayOf(ox, oy, s, fit, zoom))

            Canvas(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xFFEEEEEE))
                    .clipToBounds()
                    .pointerInput(pen, erasing, color, pageIdx) {
                        if (pen) {
                            fun px(o: Offset) = (o.x - view[0]) / view[2]
                            fun py(o: Offset) = (o.y - view[1]) / view[2]
                            detectDragGestures(
                                onDragStart = { o ->
                                    if (!erasing) sketch.beginStroke(px(o), py(o), color, 2.4f)
                                    else { sketch.beginErase(); sketch.erase(px(o), py(o), 9f) }
                                    tick++
                                },
                                onDragEnd = { if (!erasing) sketch.endStroke(); tick++; persist() },
                                onDragCancel = { if (!erasing) sketch.endStroke(); tick++ },
                                onDrag = { change, _ ->
                                    if (!erasing) sketch.extend(px(change.position), py(change.position))
                                    else sketch.erase(px(change.position), py(change.position), 9f)
                                    tick++
                                },
                            )
                        } else {
                            detectTransformGestures { centroid, pan, gz, _ ->
                                val nz = (view[4] * gz).coerceIn(1f, 5f)
                                val ns = view[3] * nz
                                // Zoom around the fingers: the page point under them stays put.
                                val pageX = (centroid.x - view[0]) / view[2]
                                val pageY = (centroid.y - view[1]) / view[2]
                                zoom = nz
                                panX = centroid.x - pageX * ns + pan.x
                                panY = centroid.y - pageY * ns + pan.y
                            }
                        }
                    },
            ) {
                tick.let { }
                withTransform({ translate(ox, oy); scale(s, s, pivot = Offset.Zero) }) {
                    drawRect(Color.White, size = androidx.compose.ui.geometry.Size(plan.pageWidth, plan.pageHeight))
                    drawIntoCanvas { c -> renderer.draw(c.nativeCanvas, plan, pageIdx) }
                    sketch.strokes.forEach { paperStroke(it.points, Color(it.color), it.width) }
                    if (sketch.liveStroke.size > 1) paperStroke(sketch.liveStroke, Color(color), 2.4f)
                }
            }
        }
        Text(
            if (pen) "Write or trace on the page. Switch to ✋ Move / zoom to enlarge it, then back to ✏ Pen."
            else "Pinch to zoom, drag to slide the page. Tap ✏ Pen to write again.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.paperStroke(pts: List<Pt>, color: Color, width: Float) {
    if (pts.size < 2) return
    val p = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
    drawPath(p, color, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
