package com.example.kidstracer.features.learning

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val LINE = Color(0xFF35445D)
private val FILLS = listOf(listOf(Color(0xFF9BE7FF), Color(0xFF4FB3E8)), listOf(Color(0xFFFFE082), Color(0xFFFFB300)))
private val DOT = Color(0xFFE65100)

private fun path(points: List<Offset>) = Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }

/** The picture of a geometry or algebra question. */
@Composable
internal fun FigureView(f: Figure) {
    Box(Modifier.clearAndSetSemantics { contentDescription = f.spoken }, contentAlignment = Alignment.Center) {
        if (f.shapes.isNotEmpty()) Canvas(Modifier.size(190.dp)) {
            f.shapes.forEachIndexed { i, s ->
                val p = path(s.map { Offset(it.x * size.width, it.y * size.height) })
                drawPath(p, Brush.verticalGradient(FILLS[i % 2])); drawPath(p, LINE, style = Stroke(4.dp.toPx(), join = StrokeJoin.Round))
            }
            f.fold?.let { (a, b) -> drawLine(DOT, Offset(a.x * size.width, a.y * size.height), Offset(b.x * size.width, b.y * size.height), 4.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 9.dp.toPx()))) }
            if (f.fold == null && f.shapes.size == 1) f.shapes[0][0].let { drawCircle(DOT, 8.dp.toPx(), Offset(it.x * size.width, it.y * size.height)) }
        }
        f.balance?.let { b -> Canvas(Modifier.widthIn(max = 340.dp).fillMaxWidth().height(170.dp)) { scale(b) } }
        f.sticks?.let { s ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (n in s.from until s.from + ShapeTasks.SHOWN) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Canvas(Modifier.width(220.dp).height(44.dp)) { sticks(s, n) }
                    Text("${s.count(n)}", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Spacer(Modifier.width(220.dp)); Text("?", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = DOT) }
            }
        }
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

private fun DrawScope.blocks(n: Int, left: Float, floor: Float, unit: Float) = repeat(n) { i ->
    val at = Offset(left + (i % ROW) * unit, floor - (i / ROW + 1) * unit); val box = Size(unit * .88f, unit * .88f)
    drawRoundRect(Color(0xFFFFB74D), at, box, CornerRadius(4.dp.toPx())); drawRoundRect(LINE, at, box, CornerRadius(4.dp.toPx()), style = Stroke(2.dp.toPx()))
}

private fun DrawScope.scale(b: Balance) {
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
        val at = Offset(start + signs + unit * .3f + (i % 2) * unit, floor - (i / 2 + 1) * unit); val box = Size(unit * .88f, unit * .88f)
        drawRoundRect(Color(0xFFFFB74D), at, box, CornerRadius(4.dp.toPx())); drawRoundRect(LINE, at, box, CornerRadius(4.dp.toPx()), style = Stroke(2.dp.toPx()))
    }
    blocks(b.right, w * .75f - minOf(b.right, ROW) * unit / 2, floor, unit)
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
