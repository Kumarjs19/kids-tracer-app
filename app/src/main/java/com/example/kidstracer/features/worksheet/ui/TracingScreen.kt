package com.example.kidstracer.features.worksheet.ui

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.kidstracer.ui.Text
import com.example.kidstracer.ui.counted
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import com.example.kidstracer.features.worksheet.engine.WritingBook
import com.example.kidstracer.features.worksheet.engine.WritingDemo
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import com.example.kidstracer.features.worksheet.engine.ViewState
import com.example.kidstracer.features.worksheet.engine.ViewTransform
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import com.example.kidstracer.ui.PageAndSide
import com.example.kidstracer.features.worksheet.data.PictureCues
import com.example.kidstracer.features.worksheet.engine.Ruling
import androidx.compose.runtime.snapshots.SnapshotStateList
import com.example.kidstracer.features.accounts.CharResult
import com.example.kidstracer.features.accounts.ClassRepository
import com.example.kidstracer.features.accounts.TracedWork
import androidx.compose.ui.graphics.PathEffect
import com.example.kidstracer.features.accounts.ItemResult
import com.example.kidstracer.features.feedback.AttemptRecorder
import com.example.kidstracer.features.feedback.StrokeAnalyzer
import com.example.kidstracer.features.feedback.TraceAttempt
import com.example.kidstracer.features.worksheet.data.CursiveGlyphs
import com.example.kidstracer.features.worksheet.data.Glyph
import com.example.kidstracer.features.worksheet.data.JoinedWord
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
private val INK_COLORS = listOf(Color(0xFF1565C0) to "Blue", Color(0xFFD32F2F) to "Red", Color(0xFF2E7D32) to "Green", Color(0xFF6A1B9A) to "Purple")

/** One line that the child drew, while the letter was at [stroke]. Its points are parts of the width of the box, so that they stay on the letter when the box changes its size. */
internal class InkLine(val points: List<Offset>, val color: Color, val stroke: Int)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TracingScreen(
    spec: AssignmentSpec,
    library: GlyphLibrary,
    onBack: () -> Unit,
    onSubmit: ((List<ItemResult>) -> Unit)? = null,
    /** False inside guided lessons, which keep their own record and should not show up as "saved work". */
    saveProgress: Boolean = true,
    /** For a lesson step: called when every item is finished, or with false when the child chooses to skip. [onBack] then means leaving. */
    onDone: ((allTraced: Boolean) -> Unit)? = null,
    /** Inside a lesson page that has its own way out at the top. */
    framed: Boolean = false,
) {
    val context = LocalContext.current
    val progressRepo = remember { ProgressRepository(SharedPrefsStore(context)) }
    val items = remember(spec, library) { // A sentence is traced word by word.
        SheetPlanner(library).plan(spec).items.flatMap { it.split(' ') } }
    val rounds = spec.repeats.coerceIn(1, 10)
    var finished by rememberSaveable { mutableStateOf(false) }
    var skippedAny by rememberSaveable { mutableStateOf(false) }
    val learner = remember { progressRepo.current().id }
    val saver = remember { SavedWork(SharedPrefsStore(context)) }
    val letters = remember { WritingBook(SharedPrefsStore(context)) }
    val leave = { if (saveProgress) saver.clear(learner, spec); if (onDone != null) onDone(!skippedAny) else onBack() }
    // Stopped half way last time? Pick up at the same letter.
    val resume = remember(spec, library) {
        if (!saveProgress) null else saver.loadPosition(learner, spec)?.takeIf { it.item in items.indices && it.char in library.shapes(items[it.item]).indices && it.round in 1..rounds }
    }
    var itemIdx by rememberSaveable { mutableIntStateOf(resume?.item ?: 0) }
    var round by rememberSaveable { mutableIntStateOf(resume?.round ?: 1) }
    var charIdx by rememberSaveable { mutableIntStateOf(resume?.char ?: 0) }
    var ink by remember { mutableStateOf(INK_COLORS[0].first) }
    val results = remember { (if (saveProgress) ClassRepository.decodeResults(saver.loadDone(learner, spec)) else emptyMap()).toMutableMap() }
    LaunchedEffect(itemIdx, round, charIdx, finished) {
        if (!saveProgress) Unit
        // Kept until the child is done with it, so that neither leaving nor turning the phone loses finished words.
        else saver.savePosition(learner, spec, TracePosition(itemIdx, round, charIdx), ClassRepository.encodeResults(results))
    }
    val recorder = remember { AttemptRecorder() }
    val settings = remember { SharedPrefsStore(context) }
    var dotted by remember { mutableStateOf(spec.dotted || settings.getInt("trace_dotted", 0) == 1) }

    BackHandler { onBack() }
    if (items.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Text("Nothing to trace yet.")
        }
        return
    }
    val item = items[itemIdx.coerceIn(0, items.lastIndex)]
    // The letters one by one, or the whole word when it is joined cursive.
    val shapes = library.shapes(item)
    val joined = CursiveGlyphs.isWord(item)
    val glyph = shapes[charIdx.coerceIn(0, shapes.lastIndex)]
    val lastChar = charIdx >= shapes.lastIndex
    val lastRound = round >= rounds
    val lastItem = itemIdx >= items.lastIndex

    fun keepResult(skipped: Boolean) {
        val drags = recorder.drags()
        val fb = StrokeAnalyzer.analyze(glyph, TraceAttempt(glyph.ch, drags, !skipped, recorder.elapsedMs()))
        val key = "$itemIdx:$charIdx"
        val mine = ClassRepository.charResult(fb, drags, if (joined) item.length else 1)
        val old = results[key]
        // The best round counts, so practising more can only help.
        if (old == null || mine.score >= old.score) results[key] = mine
        // Kept for every letter, so that one that was hard comes back on another day.
        if (!skipped && !joined) letters.add(learner, glyph.ch, fb.score, fb.wrongDirection)
        recorder.clear()
    }

    fun advance(skipped: Boolean) {
        keepResult(skipped)
        if (skipped) skippedAny = true
        if (!lastChar) { charIdx++; return }
        // One full round of this item finished (or skipped to the end of it).
        if (!skipped) progressRepo.record(Activity.TRACE, item, 1, 1)
        charIdx = 0
        if (!lastRound) { round++; return }
        round = 1
        if (!lastItem) itemIdx++ else finished = true
    }

    fun itemResults(): List<ItemResult> = items.mapIndexed { i, text ->
        ItemResult(text, library.shapes(text).indices.mapNotNull { c -> results["$i:$c"] })
    }

    val cue = library.cueFor(item[0]).takeIf { item.length <= 2 && !joined }
    val picture = cue?.let { PictureCues.emoji(library.plain(item[0])) }?.takeIf { EmojiSupport.canDraw(it) }
    val header: @Composable (big: Boolean) -> Unit = { big ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (!framed) TextButton(onClick = onBack) { Text("‹ Back") }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (joined) CursiveGlyphs.readable(item) else buildString { item.forEachIndexed { i, c -> val t = library.label(c); append(if (i == charIdx && item.length > 1) "[$t]" else t); append(' ') } }.trimEnd(),
                    style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
                )
                if (cue != null) Text((if (picture != null && !big) "$picture " else "") + "${library.plain(item[0]).uppercaseChar()} for $cue", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                if (rounds > 1) Text("Round $round of $rounds", style = MaterialTheme.typography.bodyMedium)
            }
            if (!framed) Text("Item ${itemIdx + 1} of ${items.size}")
        }
        if (big && picture != null) Text(picture, fontSize = 44.sp)
        if (resume != null && resume.item == itemIdx && resume.char == charIdx && resume.round == round) Text("Carrying on where you stopped.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF2E7D32))
        if (joined) Text(
            "Write the whole word in one go. The dots and crosses come last." + if (item.length > 4) " Turn the phone sideways for more room." else "",
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
        )
    }

    // `key` gives every letter/round a fresh tracker.
    key(itemIdx, round, charIdx) {
            val progress = remember { StrokeProgress(glyph) }
            val finger = remember { mutableStateListOf<Offset>() }
            // Every line of this letter stays, so that the child can compare the whole of it with the grey one.
            val mine = remember { mutableStateListOf<InkLine>() }
            var tick by remember { mutableIntStateOf(0) }
            val done = tick >= 0 && progress.isComplete
            val demo = remember { WritingDemo(glyph) }
            // Where the demonstration is, in milliseconds. Below zero when none is running.
            var demoMs by remember { mutableLongStateOf(-1L) }
            var demos by remember { mutableIntStateOf(0) }
            LaunchedEffect(demos) {
                if (demos == 0) return@LaunchedEffect
                val from = withFrameMillis { it }
                demoMs = 0L
                while (demoMs in 0 until demo.totalMs) { val now = withFrameMillis { it } - from; if (demoMs >= 0) demoMs = now }
                demoMs = -1L
            }
            val view = remember { TraceView() }
            val tools: @Composable () -> Unit = {
                // Tools sit above the page, where they cannot be missed.
                // On a narrow phone or with large text the colours move to the next line, so the words stay whole.
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    val tight = PaddingValues(horizontal = 14.dp)
                    Button(onClick = {
                        // The whole stroke goes, however often the finger was lifted, so that nothing of it is judged later.
                        if (progress.undo() || mine.isNotEmpty()) { recorder.dropFrom(progress.strokeIndex); finger.clear(); mine.removeAll { it.stroke >= progress.strokeIndex }; tick++ }
                    }, contentPadding = tight) { Text("↶ Undo", maxLines = 1, softWrap = false) }
                    OutlinedButton(onClick = {
                        progress.reset(); recorder.clear(); finger.clear(); mine.clear(); tick++
                    }, contentPadding = tight) { Text("⌫ Erase", maxLines = 1, softWrap = false) }
                    OutlinedButton(onClick = { demoMs = -1L; demos++ }, enabled = !done && demoMs < 0, contentPadding = tight) { Text("▶ Show me", maxLines = 1, softWrap = false) }
                }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                    INK_COLORS.forEach { (c, name) ->
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).selectable(selected = c == ink, role = Role.RadioButton) { ink = c }
                                .semantics { contentDescription = "$name ink" }
                                .padding(4.dp).clip(CircleShape).background(c)
                                .border(if (c == ink) 5.dp else 1.dp, if (c == ink) Color.Black else Color.Gray, CircleShape),
                        )
                    }
                    FilterChip(selected = dotted, onClick = { dotted = !dotted; settings.putInt("trace_dotted", if (dotted) 1 else 0) }, label = { Text("⋯ Dotted") })
                }
            }
            val end: @Composable ColumnScope.() -> Unit = {
                if (done) {
                    Text("⭐ Well done!", style = MaterialTheme.typography.titleLarge)
                    Button(
                        onClick = { advance(skipped = false) },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text(if (lastChar && lastRound && lastItem) "Finish" else "Next") }
                    // Below the button, so that the button is on the screen of a small phone too.
                    Text("Look at your own line. Did it stay on the letter?", style = MaterialTheme.typography.bodyMedium)
                } else {
                    if (tick >= 0 && progress.wrongWay) {
                        Text("Other way! Start at the red dot and follow the arrow.", style = MaterialTheme.typography.titleMedium)
                    } else if (tick >= 0 && progress.scribbled) {
                        Text("Nearly! Put your finger on the red dot and follow the grey line slowly.", style = MaterialTheme.typography.titleMedium)
                    }
                    if (onDone != null) TextButton(onClick = { onDone(false) }) { Text("Skip tracing ›") }
                    else TextButton(onClick = { advance(skipped = true) }) { Text("Skip this one ›") }
                }
            }
            val box: @Composable () -> Unit = { GlyphTraceBox(glyph, library, spec.ruling, progress, recorder, finger, mine, tick, ink, dotted, view, if (demoMs < 0) null else demo.at(demoMs)) { demoMs = -1L; tick++ } }

            // The whole letter and what to tap next are always in view. The letter takes the room that is left.
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val high = maxHeight
                when {
                    high < 480.dp && maxWidth > high -> PageAndSide(
                        page = { box() },
                        side = {
                            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) { header(false); tools(); ZoomButtons(view, glyph) }
                            Column(Modifier.fillMaxWidth().heightIn(min = 84.dp), horizontalAlignment = Alignment.CenterHorizontally, content = end)
                        },
                    )
                    // Very large letters leave no room for the page, so there it scrolls.
                    LocalDensity.current.fontScale > 1.3f -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) { header(false); tools(); box(); ZoomButtons(view, glyph); end() }
                    else -> Column(Modifier.fillMaxSize().padding(horizontal = if (framed) 0.dp else 16.dp, vertical = if (framed) 0.dp else 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        header(high >= 820.dp); tools()
                        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.TopCenter) { box() }
                        // On a low screen two fingers still zoom.
                        if (high >= 680.dp) ZoomButtons(view, glyph)
                        Column(Modifier.fillMaxWidth().heightIn(min = 108.dp), horizontalAlignment = Alignment.CenterHorizontally, content = end)
                    }
                }
            }
    }
        if (finished) {
            if (onSubmit != null) {
                AlertDialog(
                    onDismissRequest = {},
                    confirmButton = { TextButton(onClick = { onSubmit(itemResults()); saver.clear(learner, spec) }) { Text("Submit to teacher") } },
                    dismissButton = { TextButton(onClick = onBack) { Text("Not now") } },
                    title = { Text("All finished! 🎉") },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            Text("You traced ${counted(items.size, "item")}. Send your work to your teacher to see how you did.")
                            TracedWork(itemResults(), library, marks = false)
                        }
                    },
                )
            } else AlertDialog(
                onDismissRequest = leave,
                confirmButton = { TextButton(onClick = leave) { Text("Done") } },
                dismissButton = {
                    TextButton(onClick = { SheetPrintAdapter.print(context, spec, library) }) { Text("Print worksheet") }
                },
                title = { Text("All finished! 🎉") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text("You traced ${counted(items.size, "item")}${if (rounds > 1) ", $rounds times each" else ""}. Print the worksheet to practise on paper.")
                        TracedWork(itemResults(), library, marks = false)
                    }
                },
            )
        }
}

/** How a letter is zoomed, and how wide its box is. */
internal class TraceView { var state by mutableStateOf(ViewState.FIT); var wide by mutableFloatStateOf(0f) }

@Composable
private fun GlyphTraceBox(
    glyph: Glyph,
    library: GlyphLibrary,
    ruling: Ruling,
    progress: StrokeProgress,
    recorder: AttemptRecorder,
    finger: SnapshotStateList<Offset>,
    mine: SnapshotStateList<InkLine>,
    tick: Int,
    ink: Color,
    dotted: Boolean,
    view: TraceView,
    /** What the demonstration has written, or null when none is running. Any touch ends it. */
    shown: WritingDemo.Shown?,
    onChanged: () -> Unit,
) {
    val m = library.metrics
    // One letter has a square of 100 by 100 units. A joined word gets a wider box of the same height.
    val span = glyphSpan(glyph)
    val edge = remember(glyph) { glyphEdge(glyph) }
    // The free edge on the left, in units. Above and below it is [edge].
    val edgeX = span * edge / 100f
    val wide = 1f + 2f * edge / 100f
    val inkNow by rememberUpdatedState(ink)
    val joined = glyph.category == JoinedWord.WORD

    Box(
        Modifier
            .widthIn(max = if (joined) 1000.dp else 520.dp)   // in landscape the letter box stays a sensible size instead of filling the width
            // As wide as it can be, but never higher than the room there is.
            .aspectRatio(span / 100f)
            .background(Color.White)
            .clipToBounds()
            .onSizeChanged { view.wide = it.width.toFloat() }
            .semantics { contentDescription = "Tracing space" }
            // One finger traces; two fingers zoom and slide the letter and never leave a mark.
            .pointerInput(glyph, progress) {
                fun local(o: Offset): Offset {
                    val w = size.width.toFloat(); val h = size.height.toFloat()
                    val (x, y) = ViewTransform.toContent(view.state, w, h, w, h, 1f, o.x, o.y)
                    return Offset(x, y)
                }
                var scribblesBefore = 0
                var wrongBefore = 0
                var strokeBefore = 0
                detectDrawOrPinch(
                    onDrawStart = {
                        onChanged()
                        finger.clear(); progress.checkpoint(); progress.beginDrag(); recorder.begin(progress.strokeIndex)
                        scribblesBefore = progress.scribbles; wrongBefore = progress.wrongWays; strokeBefore = progress.strokeIndex
                    },
                    onDraw = { o ->
                        val p = local(o)
                        // Stroke units -> pixels: the box is [span] units wide and 100 high, with an edge around it.
                        val k = size.width / (span * wide)
                        val ux = p.x / k - edgeX - glyphOffsetX(glyph)
                        val uy = p.y / k - edge
                        finger.add(p / size.width.toFloat())
                        recorder.add(ux, uy)
                        if (progress.drag(ux, uy)) onChanged()
                    },
                    onDrawEnd = {
                        progress.beginDrag(); recorder.end()
                        // A wiped scribble, or a line the wrong way, must not count against the careful tracing that follows it.
                        if ((progress.scribbles > scribblesBefore || progress.wrongWays > wrongBefore) && progress.strokeIndex == strokeBefore) { recorder.discardLast() }
                        else if (finger.isNotEmpty()) mine.add(InkLine(finger.toList(), inkNow, strokeBefore))
                        finger.clear()
                        onChanged()
                    },
                    onDrawCancel = { progress.rollback(); recorder.cancelCurrent(); finger.clear(); onChanged() },
                    onPinch = { c, pan, z ->
                        val w = size.width.toFloat(); val h = size.height.toFloat()
                        view.state = ViewTransform.pinch(view.state, w, h, w, h, 1f, c.x, c.y, pan.x, pan.y, z, maxZoom = TRACE_MAX_ZOOM)
                    },
                    onDoubleTap = { view.state = ViewState.FIT },
                    onTap = { o ->
                        // The dot of an i is a tap.
                        val p = local(o)
                        val k = size.width / (span * wide)
                        val ux = p.x / k - edgeX - glyphOffsetX(glyph); val uy = p.y / k - edge
                        val at = progress.strokeIndex
                        if (progress.tap(ux, uy)) {
                            recorder.begin(at); recorder.add(ux, uy); recorder.add(ux + .5f, uy); recorder.end()
                            mine.add(InkLine(listOf(p, p + Offset(.5f * k, 0f)).map { it / size.width.toFloat() }, inkNow, at))
                        }
                        onChanged()
                    },
                )
            },
    ) {
    Canvas(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val vs = view.state
                val w = size.width; val h = size.height
                scaleX = vs.zoom; scaleY = vs.zoom
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = ViewTransform.originX(vs, w, w, 1f)
                translationY = ViewTransform.originY(vs, h, h, 1f)
            },
    ) {
        tick.let { }
        val k = size.width / (span * wide)
        val oy = edge * k
        fun y(u: Float) = oy + u * k
        // Guide lines for the chosen ruling.
        if (ruling.grid) {
            val cell = (m.baseline - m.top) / 4f
            var gx = 0f
            while (gx <= span * wide) { drawLine(Color(0xFFB3D4F5), Offset(gx * k, y(m.top)), Offset(gx * k, y(m.baseline)), 1f); gx += cell }
            for (n in 1..3) drawLine(Color(0xFFB3D4F5), Offset(0f, y(m.top + n * cell)), Offset(size.width, y(m.top + n * cell)), 1f)
        }
        if (ruling.top) drawLine(Color(0xFFE57373), Offset(0f, y(m.top)), Offset(size.width, y(m.top)), 1.5f)
        if (ruling.mid) drawLine(Color(0xFF64B5F6), Offset(0f, y(m.mid)), Offset(size.width, y(m.mid)), 1.5f)
        if (ruling.base) drawLine(Color(0xFF1E88E5), Offset(0f, y(m.baseline)), Offset(size.width, y(m.baseline)), 3f)
        if (ruling.descender) drawLine(Color(0xFFE57373), Offset(0f, y(m.descender)), Offset(size.width, y(m.descender)), 1.5f)

        val ox = (edgeX + glyphOffsetX(glyph)) * k
        glyph.strokes.forEachIndexed { i, st ->
            val p = Path()
            StrokePath.emit(st.segments, ComposePathSink(p), k, k, ox, oy)
            val color = when {
                // Pale at the end, so that the child's own line stands out on it.
                progress.isComplete -> Color(0xFFCDE8CF)
                i < progress.strokeIndex -> Color(0xFF43A047)
                else -> Color(0xFFBDBDBD)
            }
            if (dotted && i >= progress.strokeIndex) drawPath(p, Color(0xFF8D99A6), style = Stroke(width = 3.4f * k, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(.1f, 6.5f * k))))
            else drawPath(p, color, style = Stroke(width = 9f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        if (!progress.isComplete) {
            val st = glyph.strokes[progress.strokeIndex]
            // A word is long: show how far it has been followed, and where to put the finger to go on.
            val far = if (joined) progress.followed else emptyList()
            if (far.size > 1) {
                val p = Path().apply { moveTo(ox + far[0].x * k, y(far[0].y)); far.drop(1).forEach { lineTo(ox + it.x * k, y(it.y)) } }
                drawPath(p, Color(0xFF43A047), style = Stroke(width = 9f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            val dot = far.lastOrNull() ?: st.start
            drawCircle(Color(0xFFD32F2F), radius = 5f * k, center = Offset(ox + dot.x * k, y(dot.y)))
            // The way to go, a little further along the line. It stands out more after a line the wrong way.
            StrokePath.ahead(st.polyline, dot, 17f)?.let { (tip, way) ->
                val long = if (progress.wrongWay) 8f else 6f
                fun at(along: Float, aside: Float) = Offset(ox + (tip.x + way.x * along - way.y * aside) * k, y(tip.y + way.y * along + way.x * aside))
                val head = Path().apply { at(long, 0f).let { moveTo(it.x, it.y) }; at(-long * .6f, long * .75f).let { lineTo(it.x, it.y) }; at(-long * .6f, -long * .75f).let { lineTo(it.x, it.y) }; close() }
                drawPath(head, Color.White, style = Stroke(width = 2.4f * k, join = StrokeJoin.Round))
                drawPath(head, Color(0xFFD32F2F))
            }
        }
        if (shown != null) {
            for (line in shown.lines) drawPath(smooth(line.map { Offset(ox + it.x * k, y(it.y)) } + Offset(ox + line.last().x * k, y(line.last().y))), Color(0xFFFB8C00), style = Stroke(width = 6f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
            val pen = Offset(ox + shown.pen.x * k, y(shown.pen.y))
            drawCircle(Color.White, 6f * k, pen); drawCircle(Color(0xFFE65100), 4.6f * k, pen)
        }
        for ((line, c) in mine.map { it.points to it.color } + listOf(finger.toList() to ink)) if (line.size > 1) {
            drawPath(smooth(line.map { it * size.width }), c.copy(alpha = if (progress.isComplete) 1f else 0.75f), style = Stroke(width = 4f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
    }
}

@Composable
private fun ZoomButtons(view: TraceView, glyph: Glyph) {
    Row(Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        val zoomStep = { f: Float ->
            val w = view.wide; val h = w * 100f / glyphSpan(glyph)
            if (w > 0f) view.state = ViewTransform.pinch(view.state, w, h, w, h, 1f, w / 2f, h / 2f, 0f, 0f, f, maxZoom = TRACE_MAX_ZOOM)
        }
        OutlinedButton(onClick = { zoomStep(1f / 1.3f) }, modifier = Modifier.weight(1f)) { Text("🔍－") }
        OutlinedButton(onClick = { view.state = ViewState.FIT }, modifier = Modifier.weight(1f)) { Text("Fit") }
        OutlinedButton(onClick = { zoomStep(1.3f) }, modifier = Modifier.weight(1f)) { Text("🔍＋") }
    }
}

private const val TRACE_MAX_ZOOM = 3f

/** Free space above and below a letter, in units, so that thick lines and the red dot are never cut off. */
private const val EDGE = 6f

/** The free edge that [g] needs: more for a joined word, whose tall letters reach above the box and whose tails go below it. */
internal fun glyphEdge(g: Glyph?): Float = if (g == null) EDGE else maxOf(EDGE, 5.5f - g.minY, g.maxY - 94.5f)

/** A line through [points] without corners: it bends at each point and passes the middle between two of them. */
internal fun smooth(points: List<Offset>): Path = Path().apply {
    moveTo(points[0].x, points[0].y)
    for (i in 1 until points.lastIndex) quadraticBezierTo(points[i].x, points[i].y, (points[i].x + points[i + 1].x) / 2, (points[i].y + points[i + 1].y) / 2)
    points.last().let { lineTo(it.x, it.y) }
}

/** How many units wide the box for [g] is: 100 for a letter, more for a joined word. */
internal fun glyphSpan(g: Glyph?): Float = if (g == null) 100f else maxOf(100f, g.maxX - g.minX + 20f)

/** Centres the glyph's ink horizontally in its box. */
internal fun glyphOffsetX(g: Glyph): Float = (glyphSpan(g) - (g.maxX - g.minX)) / 2f - g.minX
