package com.example.kidstracer.features.learning

import com.example.kidstracer.ui.Text
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onClick
import com.example.kidstracer.ui.Comfort
import kotlinx.coroutines.launch
import kotlin.math.hypot
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val LINE = Color(0xFF35445D)
private val FILLS = listOf(listOf(Color(0xFF9BE7FF), Color(0xFF4FB3E8)), listOf(Color(0xFFFFE082), Color(0xFFFFB300)))
private val DOT = Color(0xFFE65100)

private fun path(points: List<Offset>) = Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }

/**
 * Pieces that the child pushes together with a finger or a tap. When the question is answered they become one shape, a folded shape
 * really folds, and a dot walks round a shape whose sides were counted. With the calm setting the end is shown at once.
 */
@Composable
private fun MovingShapes(f: Figure, solved: Boolean) {
    val go = rememberCoroutineScope(); val push = remember(f) { Animatable(0f) }; val show = remember(f) { Animatable(0f) }; val still = Comfort.calm
    suspend fun Animatable<Float, AnimationVector1D>.to(end: Float, ms: Int) { if (still) snapTo(end) else animateTo(end, tween(ms)) }
    LaunchedEffect(f, solved) { if (solved) { if (f.push != null) push.to(1f, 700); show.to(1f, if (f.push != null) 500 else if (f.fold != null) 1600 else 450 * f.shapes[0].size) } }
    fun toggle() { go.launch { push.to(if (push.targetValue < .5f) 1f else 0f, 500) } }
    val hands = if (f.push == null || solved) Modifier else Modifier
        .pointerInput(f) { detectTapGestures { toggle() } }
        .pointerInput(f) {
            // Each piece goes where the finger pushes it, and the other one comes to meet it. Let go halfway, and they finish by themselves.
            var way = 1f
            detectDragGestures(
                onDragStart = { at ->
                    val (a, b) = f.shapes.map { s -> hypot(s.map { it.x }.average() - at.x / size.width, s.map { it.y }.average() - at.y / size.height) }
                    way = if (a <= b) 1f else -1f
                },
                onDragEnd = { go.launch { push.to(if (push.value > .5f) 1f else 0f, 250) } }, onDragCancel = { go.launch { push.to(if (push.value > .5f) 1f else 0f, 250) } },
            ) { change, by ->
                change.consume()
                val far = hypot(f.push.x, f.push.y); val along = (by.x * f.push.x + by.y * f.push.y) / far / size.width * way
                go.launch { push.snapTo((push.value + along / (far * 3)).coerceIn(0f, 1f)) }
            }
        }
    Canvas(Modifier.size(190.dp).then(hands).clearAndSetSemantics { contentDescription = f.spoken; if (f.push != null && !solved) onClick("Push the pieces together") { toggle(); true } }) {
        val edge = Stroke(4.dp.toPx(), join = StrokeJoin.Round)
        fun draw(s: List<Pt>, fill: Int, alpha: Float = 1f) { if (s.size > 2) { val p = path(s.map { Offset(it.x * size.width, it.y * size.height) }); drawPath(p, Brush.verticalGradient(FILLS[fill % 2]), alpha); drawPath(p, LINE, alpha, edge) } }
        val fold = f.fold
        when {
            f.push != null -> {
                f.shapes.indices.forEach { draw(ShapeMoves.pushed(f, it, push.value), it) }
                if (show.value > 0f) draw(f.whole, 0, show.value)
            }
            fold != null -> {
                val (stays, moves) = ShapeMoves.halves(f.shapes[0], fold.first, fold.second)
                draw(f.shapes[0], 0, .25f); draw(stays, 0); draw(ShapeMoves.folded(moves, fold.first, fold.second, show.value), 1, .85f)
            }
            else -> {
                f.shapes.forEachIndexed { i, s -> draw(s, i) }
                if (f.shapes.size == 1) {
                    val s = f.shapes[0]; val done = (show.value * s.size).toInt().coerceAtMost(s.size)
                    fun at(p: Pt) = Offset(p.x * size.width, p.y * size.height)
                    val now = at(ShapeMoves.walk(s, show.value))
                    for (i in 0 until done) drawLine(DOT, at(s[i]), at(s[(i + 1) % s.size]), 6.dp.toPx(), StrokeCap.Round)
                    if (done < s.size) drawLine(DOT, at(s[done]), now, 6.dp.toPx(), StrokeCap.Round)
                    drawCircle(DOT, 8.dp.toPx(), now)
                }
            }
        }
    }
}

/** Goes from 0 to 1 once the question is answered. With the calm setting it is there at once. */
@Composable
internal fun shown(f: Figure, solved: Boolean, ms: Int): Float {
    val a = remember(f) { Animatable(0f) }; val still = Comfort.calm
    LaunchedEffect(f, solved) { if (solved) { if (still) a.snapTo(1f) else a.animateTo(1f, tween(ms, easing = LinearEasing)) } }
    return a.value
}

/** Loose dots above empty plates. When the answer is found they are dealt out one by one, and what is left over stays. */
@Composable
private fun Sharing(f: Figure, p: Plates, solved: Boolean) {
    val heap = (((p.loose - 1) / LOOSE + 1) * 26).dp; val at = shown(f, solved, minOf(p.loose * 250, 3500)); val goes = remember(p) { ShapeMoves.deal(p) }
    Canvas(Modifier.size(300.dp, heap + 12.dp + if (p.count > 3) 196.dp else 96.dp)) {
        val top = (heap + 12.dp).toPx(); val d = (if (p.loose / p.count < 5) 13 else 20).dp.toPx()
        translate(top = top) { plates(p) }
        goes.forEachIndexed { i, place ->
            val from = looseAt(p, i, 260.dp.toPx()) + Offset(20.dp.toPx(), 0f)
            val to = place?.let { (n, xy) -> plateAt(p, n) + Offset(xy.first * d, top + xy.second * d) } ?: from
            dot(lerp(from, to, (at * p.loose - i).coerceIn(0f, 1f)))
        }
    }
}

/** One short row stands in the middle. Longer heaps start at the left, so that the rows can be compared. */
private fun DrawScope.looseAt(p: Plates, i: Int, wide: Float) = (if (p.loose < LOOSE) (LOOSE - p.loose) / 2f else 0f).let { left -> Offset((i % LOOSE + .5f + left) * wide / LOOSE, (i / LOOSE * 26 + 13).dp.toPx()) }

/** The picture of a geometry or algebra question. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FigureView(f: Figure, /** The answer is found: now the picture may show it. */ solved: Boolean = false) {
    if (f.shapes.isNotEmpty() && (f.push != null || solved)) { MovingShapes(f, solved); return }
    Box(Modifier.clearAndSetSemantics { contentDescription = f.spoken }, contentAlignment = Alignment.Center) {
        if (f.shapes.isNotEmpty()) Canvas(Modifier.size(190.dp)) {
            f.shapes.forEachIndexed { i, s ->
                val p = path(s.map { Offset(it.x * size.width, it.y * size.height) })
                drawPath(p, Brush.verticalGradient(FILLS[i % 2])); drawPath(p, LINE, style = Stroke(4.dp.toPx(), join = StrokeJoin.Round))
            }
            f.fold?.let { (a, b) -> drawLine(DOT, Offset(a.x * size.width, a.y * size.height), Offset(b.x * size.width, b.y * size.height), 4.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 9.dp.toPx()))) }
            if (f.fold == null && f.shapes.size == 1) f.shapes[0][0].let { drawCircle(DOT, 8.dp.toPx(), Offset(it.x * size.width, it.y * size.height)) }
        }
        if (f.patches.isNotEmpty()) PatchesView(f, solved)
        f.stages?.let { StagesView(it, solved) }
        f.area?.let { a -> Canvas(Modifier.size(minOf(260, a.cols.sum() * 44).dp, (minOf(260, a.cols.sum() * 44) * a.rows.sum() / a.cols.sum()).dp)) { area(a) } }
        if (f.ramps.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { f.ramps.forEachIndexed { i, r -> Canvas(Modifier.size((r.along * 40).dp, (r.up * 40).dp)) { ramp(r, i) } } }
        f.shadows?.let { s -> Canvas(Modifier.widthIn(max = 340.dp).fillMaxWidth().height(170.dp)) { shadows(s) } }
        // Side by side, so that the answers and what is said about them fit on the page.
        if (f.tens.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { f.tens.forEachIndexed { i, n -> Canvas(Modifier.size(((n / 10) * 20 + 60).dp, 122.dp)) { tens(n, i) } } }
        f.plates?.let { p -> if (p.count > 0 && p.loose > 0 && p.each == 0 && p.loose / p.count in 1..9 && f.lines.isEmpty()) Sharing(f, p, solved) else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (p.loose > 0) Canvas(Modifier.size(260.dp, (((p.loose - 1) / LOOSE + 1) * 26).dp)) {
                repeat(p.loose) { i ->
                    val c = looseAt(p, i, size.width); val r = 11.dp.toPx()
                    dot(c); if (p.gone) drawLine(LINE, Offset(c.x - r, c.y + r), Offset(c.x + r, c.y - r), 4.dp.toPx(), StrokeCap.Round)
                }
            }
            if (p.count > 0) Canvas(Modifier.size(300.dp, if (p.count > 3) 196.dp else 96.dp)) { plates(p) }
            f.lines.forEach { Text(it, fontSize = 40.sp, lineHeight = 52.sp, color = LINE) }
        } }
        if (f.names.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            f.names.withIndex().chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { row.forEach { (i, n) ->
                Text("${i + 1}. $n", Modifier.weight(1f).background(CHIPS[i % CHIPS.size], RoundedCornerShape(12.dp)).padding(8.dp), fontSize = 15.sp, maxLines = 1)
            }; if (row.size < 2) Spacer(Modifier.weight(1f)) } }
        }
        f.page?.let { p -> Canvas(Modifier.size(300.dp, ((p.rows + 2) * 30).dp)) { month(p) } }
        if (f.lines.isNotEmpty() && f.plates == null) Column(horizontalAlignment = Alignment.CenterHorizontally) { f.lines.forEach { Text(it, fontSize = 40.sp, lineHeight = 52.sp, color = LINE) } }
        if (f.chart.isNotEmpty()) Column(Modifier.widthIn(max = 380.dp).background(Color.White, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) { f.chart.forEach { r ->
            Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                Text((if (f.tally) r.emoji + " " else "") + r.name, Modifier.width(if (f.tally) 136.dp else 92.dp), fontSize = 16.sp, maxLines = 1, color = LINE)
                if (f.tally) Canvas(Modifier.weight(1f).height(32.dp)) { tally(r.count) }
                // Every picture has its own box of the same width, so that the rows can be compared.
                else Row(Modifier.weight(1f)) { repeat(6) { n -> Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { if (n < r.count) Text(r.emoji, fontSize = 22.sp, lineHeight = 30.sp) } } }
            }
        } }
        f.cut?.let { c -> Canvas(Modifier.size(if (c.round) 190.dp else 280.dp, if (c.round) 190.dp else 110.dp)) { cut(c) } }
        f.spot?.let { s -> Canvas(Modifier.size(260.dp, 190.dp)) { spot(s) } }
        f.balance?.let { b -> val at = shown(f, solved, 1200); Canvas(Modifier.widthIn(max = 340.dp).fillMaxWidth().height(170.dp)) { scale(b, at) } }
        f.sticks?.let { s ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (n in s.from until s.from + ShapeTasks.SHOWN) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Canvas(Modifier.width(220.dp).height(44.dp)) { sticks(s, n) }
                    Text("${s.count(n)}", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { val next = s.from + ShapeTasks.SHOWN; val at = shown(f, solved, 1000)
                    // The next picture is laid down when its number is found.
                    Canvas(Modifier.width(220.dp).height(44.dp)) { if (at > 0f) clipRect(right = size.width * at) { sticks(s, next) } }
                    Text(if (solved) "${s.count(next)}" else "?", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = DOT) }
            }
        }
    }
}

/** Four lines and one across them for each five. */
private fun DrawScope.tally(count: Int) {
    val step = 9.dp.toPx(); val wide = 3.5.dp.toPx(); val between = 14.dp.toPx(); val bundle = 3 * step + between
    for (b in 0 until count / 5 + 1) {
        val n = minOf(4, count - b * 5); val left = wide + b * bundle + b * step * .6f
        repeat(maxOf(n, 0)) { i -> drawLine(LINE, Offset(left + i * step, 0f), Offset(left + i * step, size.height), wide, StrokeCap.Round) }
        if (count - b * 5 >= 5) drawLine(DOT, Offset(left - step * .5f, size.height * .85f), Offset(left + 3.5f * step, size.height * .15f), wide, StrokeCap.Round)
    }
}

private val BLUE = Color(0xFF64B5F6); private val ORANGE = Color(0xFFFFB74D); private val GREEN = Color(0xFF81C784)

private fun DrawScope.write(text: String, at: Offset, high: Float) = drawIntoCanvas {
    val paint = android.graphics.Paint().apply { isAntiAlias = true; textSize = high; textAlign = android.graphics.Paint.Align.CENTER; color = 0xFF263238.toInt(); typeface = android.graphics.Typeface.DEFAULT_BOLD }
    it.nativeCanvas.drawText(text, at.x, at.y + high * .35f, paint)
}

/** Small squares, coloured by the part they belong to. With letters the small squares are left out, because a and b can be any number. */
private fun DrawScope.area(a: Area) {
    val u = size.width / a.cols.sum(); val gap = if (a.cols.size > 1) 3.dp.toPx() else 0f
    var y = 0f
    a.rows.forEachIndexed { r, high ->
        var x = 0f
        a.cols.forEachIndexed { c, wide ->
            val fill = if (r == 0 && c == 0) BLUE else if (r == c) GREEN else ORANGE
            drawRect(fill, Offset(x, y), Size(wide * u, high * u))
            if (!a.letters) for (i in 0 until wide) for (j in 0 until high) drawRect(Color.White, Offset(x + i * u, y + j * u), Size(u, u), style = Stroke(1.5.dp.toPx()))
            drawRect(LINE, Offset(x, y), Size(wide * u, high * u), style = Stroke(maxOf(gap, 2.dp.toPx())))
            if (a.letters) write(listOf("a×a", "a×b", "b×b")[r + c], Offset(x + wide * u / 2, y + high * u / 2), minOf(minOf(wide, high) * u * .42f, 30.dp.toPx()))
            x += wide * u
        }
        y += high * u
    }
}

/** A ramp on squared paper, so that along and up can be counted. */
private fun DrawScope.ramp(r: Ramp, n: Int) {
    val u = size.width / r.along
    for (i in 0..r.along) drawLine(Color(0xFFCFD8DC), Offset(i * u, 0f), Offset(i * u, size.height), 1.5.dp.toPx())
    for (j in 0..r.up) drawLine(Color(0xFFCFD8DC), Offset(0f, j * u), Offset(size.width, j * u), 1.5.dp.toPx())
    val p = path(listOf(Offset(0f, size.height), Offset(size.width, size.height), Offset(size.width, 0f)))
    drawPath(p, Brush.verticalGradient(FILLS[n % 2]), alpha = .85f); drawPath(p, LINE, style = Stroke(4.dp.toPx(), join = StrokeJoin.Round))
}

/** The stick on the left, the tree on the right, both drawn to the same measure. The tree has no blocks to count, only a question mark. */
private fun DrawScope.shadows(s: Shadows) {
    val long = s.tree * s.times; val short = s.stick * s.times
    val u = minOf(size.width / (long + short + 2.6f), size.height / (s.tree + 1.4f)); val floor = size.height - u * .8f; val thin = 3.dp.toPx()
    drawCircle(Color(0xFFFFD54F), u * .45f, Offset(u * .5f, u * .5f))
    fun shadow(x: Float, n: Int) {
        for (i in 0 until n) { drawRect(Color(0xFF90A4AE), Offset(x + i * u, floor), Size(u, u * .4f)); drawRect(LINE, Offset(x + i * u, floor), Size(u, u * .4f), style = Stroke(1.5.dp.toPx())) }
        write("$n", Offset(x + n * u / 2, floor + u * .62f), minOf(u * .42f, 20.dp.toPx()))
    }
    fun rays(x: Float, tall: Int, n: Int) = drawLine(Color(0xFFFFB300), Offset(x, floor - tall * u), Offset(x + n * u, floor), thin, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx())))
    val a = u * .8f; val b = a + short * u + u * 1.4f
    shadow(a, short); rays(a, s.stick, short)
    for (i in 0 until s.stick) { drawRect(Color(0xFFBC8F6A), Offset(a - u * .16f, floor - (i + 1) * u), Size(u * .32f, u)); drawRect(LINE, Offset(a - u * .16f, floor - (i + 1) * u), Size(u * .32f, u), style = Stroke(1.5.dp.toPx())) }
    write("${s.stick}", Offset(a - u * .5f, floor - s.stick * u / 2), minOf(u * .5f, 20.dp.toPx()))
    shadow(b, long); rays(b, s.tree, long)
    drawRect(Color(0xFF8D6E63), Offset(b - u * .1f, floor - s.tree * u * .6f), Size(u * .2f, s.tree * u * .6f))
    val r = s.tree * u * .34f
    drawOval(Color(0xFF66BB6A), Offset(b - r * .8f, floor - s.tree * u), Size(r * 1.6f, s.tree * u * .72f))
    write("?", Offset(b, floor - s.tree * u * .62f), minOf(s.tree * u * .4f, 34.dp.toPx()))
}

/** Pieces of a circle that begin at the top, or pieces of a bar from the left. */
private fun DrawScope.cut(c: Cut) {
    val line = Stroke(4.dp.toPx(), join = StrokeJoin.Round); val edge = 3.dp.toPx(); var from = 0f
    val box = Size(size.width - 2 * edge, size.height - 2 * edge)
    c.shares.forEachIndexed { i, share ->
        val fill = if (i < c.coloured) BLUE else Color(0xFFFFF3D6)
        if (c.round) {
            drawArc(fill, from * 360 - 90, share * 360, true, Offset(edge, edge), box); drawArc(LINE, from * 360 - 90, share * 360, true, Offset(edge, edge), box, style = line)
        } else {
            val at = Offset(edge + from * box.width, edge); val part = Size(share * box.width, box.height); drawRect(fill, at, part); drawRect(LINE, at, part, style = line)
        }
        from += share
    }
}

private const val LOOSE = 10

private fun DrawScope.dot(at: Offset) { drawCircle(Color(0xFFFF8A65), 9.dp.toPx(), at); drawCircle(LINE, 9.dp.toPx(), at, style = Stroke(1.5.dp.toPx())) }

/** Bars of ten cubes, then the single ones in two rows of up to five, so that they can be seen at once. */
private fun DrawScope.tens(n: Int, row: Int) {
    val u = 12.dp.toPx(); val wide = 20.dp.toPx(); val fill = if (row == 0) BLUE else GREEN; val thin = Stroke(1.dp.toPx())
    fun cube(x: Float, y: Float) { drawRect(fill, Offset(x, y), Size(u, u)); drawRect(LINE, Offset(x, y), Size(u, u), style = thin) }
    for (t in 0 until n / 10) for (c in 0 until 10) cube(t * wide, c * u)
    for (i in 0 until n % 10) cube(n / 10 * wide + 6.dp.toPx() + (i / 5) * wide, (9 - i % 5) * u - (i % 5) * 4.dp.toPx())
}

/** At most three plates in a row. */
private fun DrawScope.plateAt(p: Plates, i: Int): Offset {
    val rows = (p.count - 1) / 3 + 1; val inRow = if (i / 3 < rows - 1) 3 else p.count - (rows - 1) * 3
    return Offset(size.width / 2 + (i % 3 - (inRow - 1) / 2f) * 100.dp.toPx(), 48.dp.toPx() + i / 3 * 100.dp.toPx())
}

private fun DrawScope.plates(p: Plates) {
    val r = 44.dp.toPx()
    for (i in 0 until p.count) {
        val c = plateAt(p, i)
        drawCircle(Color.White, r, c); drawCircle(Color(0xFFB0BEC5), r, c, style = Stroke(3.dp.toPx())); drawCircle(Color(0xFFE3E8EC), r * .78f, c, style = Stroke(1.5.dp.toPx()))
        val d = (if (p.each < 5) 13 else 20).dp.toPx()
        plateDots(p.each).forEach { (x, y) -> dot(c + Offset(x * d, y * d)) }
    }
}

private fun DrawScope.sign(s: Sign, c: Offset, r: Float) {
    val fill = Brush.verticalGradient(listOf(Color(0xFFE1BEE7), Color(0xFF9C5CC4)), c.y - r, c.y + r); val edge = Stroke(3.dp.toPx(), join = StrokeJoin.Round)
    when (s) {
        Sign.CIRCLE -> { drawCircle(fill, r, c); drawCircle(LINE, r, c, style = edge) }
        Sign.SQUARE -> Offset(c.x - r * .9f, c.y - r * .8f).let { drawRect(fill, it, Size(r * 1.8f, r * 1.8f)); drawRect(LINE, it, Size(r * 1.8f, r * 1.8f), style = edge) }
        Sign.TRIANGLE -> path(listOf(Offset(c.x, c.y - r), Offset(c.x + r * 1.1f, c.y + r), Offset(c.x - r * 1.1f, c.y + r))).let { drawPath(it, fill); drawPath(it, LINE, style = edge) }
    }
}

/** Blocks stand in rows of [ROW] from the bottom, so that they can be counted. */
private const val ROW = 4

private fun DrawScope.block(at: Offset, unit: Float, alpha: Float = 1f) = Size(unit * .88f, unit * .88f).let { box ->
    drawRoundRect(Color(0xFFFFB74D), at, box, CornerRadius(4.dp.toPx()), alpha = alpha); drawRoundRect(LINE, at, box, CornerRadius(4.dp.toPx()), style = Stroke(2.dp.toPx()), alpha = alpha)
}

/** After the answer, [at] goes to 1: the same blocks are lifted from both sides, and the sign shows its number. */
private fun DrawScope.scale(b: Balance, at: Float) {
    val w = size.width; val floor = size.height * .66f; val unit = w * .4f / ROW / 1.15f
    // Foot and beam.
    val foot = path(listOf(Offset(w / 2, floor + 10.dp.toPx()), Offset(w * .6f, size.height), Offset(w * .4f, size.height)))
    drawPath(foot, Color(0xFFBCAAA4)); drawPath(foot, LINE, style = Stroke(3.dp.toPx(), join = StrokeJoin.Round))
    drawRoundRect(Color(0xFF8D6E63), Offset(w * .02f, floor + 2.dp.toPx()), Size(w * .96f, 10.dp.toPx()), CornerRadius(5.dp.toPx()))
    // Signs first, then loose blocks beside them.
    val r = unit * .72f; val signs = b.times * r * 2.4f; val extra = if (b.extra > 0) minOf(b.extra, 2) * unit + unit * .3f else 0f
    val start = w * .25f - (signs + extra) / 2
    repeat(b.times) { sign(b.sign, Offset(start + r * 1.2f + it * r * 2.4f, floor - r), r) }
    repeat(b.extra) { i ->
        block(Offset(start + signs + unit * .3f + (i % 2) * unit, floor - (i / 2 + 1) * unit - at * unit), unit, 1 - at)
    }
    repeat(b.right) { i ->
        val gone = i >= b.right - b.extra
        block(Offset(w * .75f - minOf(b.right, ROW) * unit / 2 + (i % ROW) * unit, floor - (i / ROW + 1) * unit - if (gone) at * unit else 0f), unit, if (gone) 1 - at else 1f)
    }
    if (at == 1f) repeat(b.times) { write("${(b.right - b.extra) / b.times}", Offset(start + r * 1.2f + it * r * 2.4f, floor - r * .7f), r * 1.1f) }
}

private fun DrawScope.sticks(s: Sticks, n: Int) {
    val h = size.height; val side = minOf(h * .86f, size.width / 5.6f); val bottom = h * .95f
    fun stick(a: Offset, b: Offset) { drawLine(LINE, a, b, 6.dp.toPx(), StrokeCap.Round); drawLine(Color(0xFFFFCC80), a, b, 3.dp.toPx(), StrokeCap.Round) }
    val tall = side * sin(PI / 3).toFloat(); val half = side * cos(PI / 3).toFloat(); val x0 = 6.dp.toPx()
    repeat(n) { i ->
        if (s.corners == 4) {
            val x = x0 + i * (if (s.joined) side else side * 1.3f); val a = Offset(x, bottom); val b = Offset(x + side, bottom); val c = Offset(x + side, bottom - side); val d = Offset(x, bottom - side)
            if (i == 0 || !s.joined) stick(a, d)
            stick(a, b); stick(b, c); stick(d, c)
        } else if (s.joined) {
            // Every second triangle stands on its head.
            val x = x0 + i * half; val up = i % 2 == 0; val y1 = if (up) bottom else bottom - tall; val y2 = if (up) bottom - tall else bottom
            val a = Offset(x, y1); val b = Offset(x + side, y1); val top = Offset(x + half, y2)
            if (i == 0) stick(a, top)
            stick(a, b); stick(top, b)
        } else {
            val x = x0 + i * side * 1.2f; val a = Offset(x, bottom); val b = Offset(x + side, bottom); val top = Offset(x + half, bottom - tall)
            stick(a, b); stick(b, top); stick(top, a)
        }
    }
}

private val CHIPS = listOf(Color(0xFFFFE9A8), Color(0xFFCDEFCB), Color(0xFFC9E6FA), Color(0xFFE5D4F8))

/** A month with the names of the days on top. The marked day has a ring. */
private fun DrawScope.month(p: MonthPage) {
    val w = size.width / 7; val h = 30.dp.toPx(); val round = CornerRadius(14.dp.toPx())
    drawRoundRect(Color.White, size = size, cornerRadius = round); drawRoundRect(Color(0xFFE57373), size = Size(size.width, h), cornerRadius = round)
    write(p.month, Offset(size.width / 2, h / 2), 20.dp.toPx())
    CalendarTasks.DAYS.forEachIndexed { i, d -> write(d.take(3), Offset((i + .5f) * w, h * 1.5f), 13.dp.toPx()) }
    drawLine(LINE, Offset(0f, h * 2), Offset(size.width, h * 2), 2.dp.toPx())
    for (n in 1..p.days) (p.first + n - 1).let { at ->
        val c = Offset((at % 7 + .5f) * w, (at / 7 + 2.5f) * h)
        if (n == p.mark) { drawCircle(Color(0xFFFFE082), h * .46f, c); drawCircle(DOT, h * .46f, c, style = Stroke(3.dp.toPx())) }
        write("$n", c, 16.dp.toPx())
    }
    drawRoundRect(LINE, size = size, cornerRadius = round, style = Stroke(2.dp.toPx()))
}

/** A red ball and a brown box. What is drawn last is in front. */
private fun DrawScope.spot(s: BallSpot) {
    val floor = size.height * .92f; val r = size.height * .15f; val side = size.height * .46f
    val mid = size.width / 2; val high = if (s == BallSpot.UNDER) floor - r * 2.3f else floor
    fun ball(x: Float, y: Float) { drawCircle(Color(0xFFE53935), r, Offset(x, y)); drawCircle(LINE, r, Offset(x, y), style = Stroke(3.dp.toPx())); drawCircle(Color(0x99FFFFFF), r * .25f, Offset(x - r * .35f, y - r * .4f)) }
    fun back(x: Float) { drawRect(Color(0xFF8D5A33), Offset(x - side / 2, high - side), Size(side, side)); drawRect(LINE, Offset(x - side / 2, high - side), Size(side, side), style = Stroke(3.dp.toPx())) }
    fun front(x: Float, open: Boolean) = (if (open) side * .55f else side).let { t -> drawRect(Color(0xFFD9A066), Offset(x - side / 2, high - t), Size(side, t)); drawRect(LINE, Offset(x - side / 2, high - t), Size(side, t), style = Stroke(3.dp.toPx())) }
    drawLine(Color(0xFFB0BEC5), Offset(0f, floor), Offset(size.width, floor), 4.dp.toPx(), StrokeCap.Round)
    when (s) {
        BallSpot.IN -> { back(mid); ball(mid, high - side * .62f); front(mid, open = true) }
        BallSpot.ON -> { front(mid, open = false); ball(mid, high - side - r) }
        BallSpot.UNDER -> { // The box stands on two bricks.
            for (x in listOf(mid - side * .42f, mid + side * .42f)) drawRect(LINE, Offset(x - 5.dp.toPx(), high), Size(10.dp.toPx(), floor - high)); front(mid, open = false); ball(mid, floor - r)
        }
        BallSpot.BEHIND -> { ball(mid + side * .28f, high - side - r * .1f); front(mid, open = false) }
        BallSpot.FRONT -> { front(mid, open = false); ball(mid - side * .1f, floor - r + 6.dp.toPx()) }
        BallSpot.NEXT -> { front(mid - side * .5f, open = false); ball(mid + side * .5f, floor - r) }
        BallSpot.BETWEEN -> { front(mid - side, open = false); front(mid + side, open = false); ball(mid, floor - r) }
    }
}
