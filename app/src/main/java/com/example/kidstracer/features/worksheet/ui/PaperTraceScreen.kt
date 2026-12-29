@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.example.kidstracer.features.worksheet.ui

import com.example.kidstracer.ui.Comfort
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.kidstracer.ui.Text
import com.example.kidstracer.ui.counted
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.verticalScroll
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
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.example.kidstracer.features.worksheet.engine.ViewState
import com.example.kidstracer.features.worksheet.engine.ViewTransform
import androidx.compose.ui.unit.dp
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.worksheet.engine.SavedWork
import com.example.kidstracer.features.sketch.Sketch
import com.example.kidstracer.features.sketch.SketchStroke
import com.example.kidstracer.features.worksheet.data.GlyphLibrary
import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.SheetOwner
import com.example.kidstracer.features.worksheet.engine.SheetPlanner
import java.text.DateFormat
import java.util.Date

private val PAPER_COLORS = listOf(0xFF1565C0L, 0xFFD32F2FL, 0xFF2E7D32L, 0xFF212121L)

/**
 * The whole printed worksheet on screen. Write or trace straight onto the page with a finger:
 * grey letters, blank rows, lines, pictures - exactly as printed. One finger writes; two fingers zoom and slide
 * without ever leaving a mark. Full screen and landscape give the page more room. Each page keeps its own
 * writing, with undo and eraser.
 */
@Composable
fun PaperTraceScreen(
    spec: AssignmentSpec, library: GlyphLibrary, onBack: () -> Unit,
    /** For an assignment: the words on the button that hands the pages in, and what happens then. */
    sendTo: String = "", onSend: ((List<List<SketchStroke>>) -> Unit)? = null,
) {
    val context = LocalContext.current
    val student = remember { ProgressRepository(SharedPrefsStore(context)).current() }
    val learner = student.id
    val owner = remember { SheetOwner(student.name, student.grade, student.school, DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date())) }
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
        saver.savePaperSoon(learner, spec, sketches.map { it.strokes })
        savedMsg = "Saved ✓"
    }
    BackHandler { persist(); onBack() }
    var sent by remember { mutableStateOf(false) }
    DisposableEffect(plan) { onDispose { if (!sent) saver.savePaperSoon(learner, spec, sketches.map { it.strokes }) } }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }
    var pen by remember { mutableStateOf(true) }
    var erasing by remember { mutableStateOf(false) }
    var color by remember { mutableStateOf(PAPER_COLORS[0]) }
    var vs by remember { mutableStateOf(ViewState.FIT) }
    var fullScreen by rememberSaveable { mutableStateOf(false) }
    FullScreenEffect(fullScreen)
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val pageIdx = page.coerceIn(0, plan.pages.size - 1)
    val sketch = sketches[pageIdx]
    val inkOn = pen && !erasing

    val tight = PaddingValues(horizontal = 12.dp)
    // Each control takes a Modifier so the same buttons serve the portrait row and the landscape side panel.
    @Composable fun PenChip(m: Modifier) = FilterChip(selected = pen && !erasing, onClick = { pen = true; erasing = false }, label = { Text("✏ Pen", maxLines = 1, softWrap = false) }, modifier = m)
    @Composable fun RubChip(m: Modifier) = FilterChip(selected = pen && erasing, onClick = { pen = true; erasing = true }, label = { Text("⌫ Rub", maxLines = 1, softWrap = false) }, modifier = m)
    @Composable fun MoveChip(m: Modifier) = FilterChip(selected = !pen, onClick = { pen = false }, label = { Text("✋ Slide", maxLines = 1, softWrap = false) }, modifier = m)
    @Composable fun UndoBtn(m: Modifier) = Button(enabled = sketch.canUndo, onClick = { sketch.undo(); tick++; persist() }, modifier = m, contentPadding = tight) { Text("↶ Undo", maxLines = 1, softWrap = false) }
    @Composable fun Dot(c: Long) = Box(
        Modifier.padding(vertical = 4.dp).size(40.dp).clip(CircleShape).background(Color(c))
            .border(if (c == color && inkOn) 4.dp else 1.dp, if (c == color && inkOn) Color.Black else Color.Gray, CircleShape)
            .clickable { color = c; pen = true; erasing = false },
    )
    @Composable fun SaveBtn(m: Modifier) = OutlinedButton(onClick = { persist() }, modifier = m, contentPadding = tight) { Text("💾 Save", maxLines = 1, softWrap = false) }
    @Composable fun ClearBtn(m: Modifier) = OutlinedButton(onClick = { sketch.clear(); tick++; persist() }, modifier = m, contentPadding = tight) { Text("Clear", maxLines = 1, softWrap = false) }
    @Composable fun FitBtn(m: Modifier) = OutlinedButton(onClick = { vs = ViewState.FIT }, modifier = m, contentPadding = tight) { Text("Fit", maxLines = 1, softWrap = false) }
    @Composable fun FullBtn(m: Modifier) = OutlinedButton(onClick = { fullScreen = !fullScreen }, modifier = m, contentPadding = tight) { Text(if (fullScreen) "⤡ Exit" else "⛶ Full", maxLines = 1, softWrap = false) }

    var asking by remember { mutableStateOf(false) }
    // Handed in, the page is finished: doing it again starts with an empty one.
    @Composable fun SendBtn(m: Modifier) {
        if (onSend == null) return
        Button(enabled = tick >= 0 && sketches.any { it.strokes.isNotEmpty() }, onClick = { asking = true }, modifier = m.heightIn(min = 48.dp)) { Text("📌 $sendTo") }
    }
    if (asking && onSend != null) AlertDialog(
        onDismissRequest = { asking = false },
        confirmButton = { TextButton(onClick = { sent = true; onSend(sketches.map { it.strokes }); saver.clear(learner, spec) }) { Text("Send") } },
        dismissButton = { TextButton(onClick = { asking = false }) { Text("Keep writing") } },
        title = { Text("Finished?") },
        text = { Text(sketches.count { it.strokes.isEmpty() }.let { if (it == 0) "Your teacher will see all your pages." else "${counted(it, "page")} still empty. You can send it anyway." }) },
    )

    @Composable fun PageArea(m: Modifier) {
        BoxWithConstraints(m.border(1.dp, Color.LightGray)) {
            val wPx = constraints.maxWidth.toFloat()
            val hPx = constraints.maxHeight.toFloat()
            val fit = minOf(wPx / plan.pageWidth, hPx / plan.pageHeight)
            val ox = ViewTransform.originX(vs, wPx, plan.pageWidth, fit)
            val oy = ViewTransform.originY(vs, hPx, plan.pageHeight, fit)
            val s = fit * vs.zoom
            // The handlers must not restart while a pinch is in progress, so they read the latest view through this holder.
            val view by rememberUpdatedState(floatArrayOf(ox, oy, s, fit))
            val current by rememberUpdatedState(vs)

            Canvas(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xFFEEEEEE))
                    .clipToBounds()
                    .semantics { contentDescription = "Worksheet page ${pageIdx + 1}" }
                    .pointerInput(pen, erasing, color, pageIdx) {
                        fun px(o: Offset) = (o.x - view[0]) / view[2]
                        fun py(o: Offset) = (o.y - view[1]) / view[2]
                        fun zoomBy(c: Offset, pan: Offset, z: Float) {
                            vs = ViewTransform.pinch(
                                current, size.width.toFloat(), size.height.toFloat(), plan.pageWidth, plan.pageHeight,
                                view[3], c.x, c.y, pan.x, pan.y, z, maxZoom = PAPER_MAX_ZOOM,
                            )
                        }
                        if (pen) {
                            // One finger writes; two fingers only zoom and slide, and cancel any stroke in progress.
                            detectDrawOrPinch(
                                onDrawStart = { o ->
                                    if (!erasing) sketch.beginStroke(px(o), py(o), color, 2.4f)
                                    else { sketch.beginErase(); sketch.erase(px(o), py(o), 9f) }
                                    tick++
                                },
                                onDraw = { o ->
                                    if (!erasing) sketch.extend(px(o), py(o)) else sketch.erase(px(o), py(o), 9f)
                                    tick++
                                },
                                onDrawEnd = { if (!erasing) sketch.endStroke(); tick++; persist() },
                                onDrawCancel = { sketch.cancelStroke(); tick++ },
                                onPinch = { c, pan, z -> zoomBy(c, pan, z) },
                                onDoubleTap = { vs = ViewState.FIT },
                            )
                        } else {
                            detectTransformGestures { centroid, pan, gz, _ -> zoomBy(centroid, pan, gz) }
                        }
                    },
            ) {
                tick.let { }
                withTransform({ translate(ox, oy); scale(s, s, pivot = Offset.Zero) }) {
                    drawRect(Color.White, size = androidx.compose.ui.geometry.Size(plan.pageWidth, plan.pageHeight))
                    drawIntoCanvas { c -> renderer.draw(c.nativeCanvas, plan, pageIdx, owner = owner) }
                    sketch.strokes.forEach { paperStroke(it.points, Color(it.color), it.width) }
                    if (sketch.liveStroke.size > 1) paperStroke(sketch.liveStroke, Color(color), 2.4f)
                }
            }
        }
    }

    val hint = if (pen) "One finger writes. Two fingers zoom and slide. Double-tap to fit the page."
    else "Slide the page with one finger or pinch to zoom. Tap ✏ Pen to write again."

    if (landscape) {
        // Landscape: the page takes the whole height, the tools sit in a side panel.
        Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!Comfort.leftHanded) PageArea(Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.width(190.dp).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!fullScreen) {
                    TextButton(onClick = { persist(); onBack() }) { Text("‹ Back") }
                    Text("Page ${pageIdx + 1}/${plan.pages.size}", style = MaterialTheme.typography.titleSmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(enabled = pageIdx > 0, onClick = { page = pageIdx - 1 }, modifier = Modifier.weight(1f)) { Text("‹") }
                    OutlinedButton(enabled = pageIdx < plan.pages.size - 1, onClick = { page = pageIdx + 1 }, modifier = Modifier.weight(1f)) { Text("›") }
                }
                PenChip(Modifier.fillMaxWidth()); RubChip(Modifier.fillMaxWidth()); MoveChip(Modifier.fillMaxWidth())
                UndoBtn(Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { PAPER_COLORS.take(2).forEach { Dot(it) } }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { PAPER_COLORS.drop(2).forEach { Dot(it) } }
                SaveBtn(Modifier.fillMaxWidth()); ClearBtn(Modifier.fillMaxWidth()); FitBtn(Modifier.fillMaxWidth()); FullBtn(Modifier.fillMaxWidth()); SendBtn(Modifier.fillMaxWidth())
                if (savedMsg.isNotEmpty()) Text(savedMsg, style = MaterialTheme.typography.bodySmall, color = Color(0xFF2E7D32))
                if (!fullScreen) Text(hint, style = MaterialTheme.typography.bodySmall)
            }
            if (Comfort.leftHanded) PageArea(Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!fullScreen) Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { persist(); onBack() }) { Text("‹ Back") }
                if (savedMsg.isNotEmpty()) Text(savedMsg, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Color(0xFF2E7D32)) else Spacer(Modifier.weight(1f))
                if (plan.pages.size > 1) {
                    TextButton(enabled = pageIdx > 0, onClick = { page = pageIdx - 1 }) { Text("‹") }
                    Text("Page ${pageIdx + 1}/${plan.pages.size}")
                    TextButton(enabled = pageIdx < plan.pages.size - 1, onClick = { page = pageIdx + 1 }) { Text("›") }
                }
            }
            // Everything a child needs is on screen at once. What does not fit in a line moves to the next one, and words stay whole.
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PenChip(Modifier); RubChip(Modifier); MoveChip(Modifier)
                PAPER_COLORS.forEach { Dot(it) }
                UndoBtn(Modifier); ClearBtn(Modifier); SaveBtn(Modifier); FitBtn(Modifier); FullBtn(Modifier)
            }
            PageArea(Modifier.weight(1f).fillMaxWidth())
            SendBtn(Modifier.fillMaxWidth())
            if (!fullScreen) Text(hint, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private const val PAPER_MAX_ZOOM = 4f

/** Finished pages with what was written on them, one under the other. Only to look at. */
@Composable
fun PaperWork(spec: AssignmentSpec, library: GlyphLibrary, pages: List<List<SketchStroke>>, stamps: List<Stamp> = emptyList(), owner: SheetOwner? = null) {
    val plan = remember(spec, library) { SheetPlanner(library).plan(spec) }
    val renderer = remember(library) { SheetRenderer(library) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        plan.pages.indices.forEach { i ->
            Canvas(Modifier.fillMaxWidth().aspectRatio(plan.pageWidth / plan.pageHeight).border(1.dp, Color.LightGray).background(Color.White).clipToBounds()) {
                val s = size.width / plan.pageWidth
                withTransform({ scale(s, s, pivot = Offset.Zero) }) {
                    drawIntoCanvas { c -> renderer.draw(c.nativeCanvas, plan, i, plan.pageWidth - plan.margin - maxOf(plan.margin, stampsWidth(stamps.size) + 18f), owner) }
                    pages.getOrNull(i)?.forEach { paperStroke(it.points, Color(it.color), it.width) }
                    drawIntoCanvas { c -> drawStamps(c.nativeCanvas, stamps, plan.pageWidth - 10f, STAMP_TOP) }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.paperStroke(pts: List<Pt>, color: Color, width: Float) {
    if (pts.size < 2) return
    val p = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
    drawPath(p, color, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
