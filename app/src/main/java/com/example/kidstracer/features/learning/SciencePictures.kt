package com.example.kidstracer.features.learning

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.ui.Text

private val INK = Color(0xFF35445D)
private val SPACE = Color(0xFF16213E)
private val SOIL = Color(0xFF8D6E63)
private val LEAF = Color(0xFF66BB6A)
private val STEM = Color(0xFF388E3C)
private val COVERS = listOf(Color(0xFF64B5F6), Color(0xFFFFB74D))
private val COUNTED = listOf(Color(0xFF1E88E5), Color(0xFFFB8C00))
private val AROUND = Color(0xFFE65100)

/** Shapes on squared paper. After the answer the squares are counted once more, one by one, or the ant's way round is drawn. */
@Composable
internal fun PatchesView(f: Figure, solved: Boolean) {
    val at = shown(f, solved, 1400)
    val unit = if (f.patches.size > 1) minOf(34, 300 / f.patches.sumOf { it.cols + 1 }) else 44
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.Bottom) {
        f.patches.forEachIndexed { i, p -> Canvas(Modifier.size((p.cols * unit + 8).dp, (p.rows * unit + 8).dp)) { patch(p, i, at, f.edge) } }
    }
}

private fun DrawScope.patch(p: Patch, n: Int, at: Float, edge: Boolean) {
    val m = 4.dp.toPx(); val u = (size.width - 2 * m) / p.cols; val thin = 2.dp.toPx()
    val all = p.cells + p.halves
    all.sortedWith(compareBy({ it.second }, { it.first })).forEachIndexed { i, c ->
        val x = m + c.first * u; val y = m + c.second * u; val fill = if (!edge && at * all.size > i + .5f) COUNTED[n % 2] else COVERS[n % 2]
        if (c in p.halves) {
            val half = Path().apply { moveTo(x, y + u); lineTo(x + u, y + u); lineTo(x + u, y); close() }
            drawRect(INK.copy(alpha = .25f), Offset(x, y), Size(u, u), style = Stroke(thin / 2)); drawPath(half, fill); drawPath(half, INK, style = Stroke(thin))
        } else { drawRect(fill, Offset(x, y), Size(u, u)); drawRect(INK, Offset(x, y), Size(u, u), style = Stroke(thin)) }
    }
    if (!edge) return
    // Only rectangles have their edge walked: along the top, down, back and up again.
    val w = p.cols; val h = p.rows
    fun spot(s: Float): Offset = when { s <= w -> Offset(s, 0f); s <= w + h -> Offset(w.toFloat(), s - w); s <= 2 * w + h -> Offset(2f * w + h - s, h.toFloat()); else -> Offset(0f, 2f * (w + h) - s) }.let { Offset(m + it.x * u, m + it.y * u) }
    val round = 2f * (w + h); val gone = at * round; val thick = 5.dp.toPx()
    for (s in 0 until p.edge) {
        drawLine(if (gone >= s + 1) AROUND else AROUND.copy(alpha = .35f), spot(s.toFloat()), spot(s + 1f), thick, StrokeCap.Round)
        if (gone > s && gone < s + 1) drawLine(AROUND, spot(s.toFloat()), spot(gone), thick, StrokeCap.Round)
    }
    for (s in 0 until p.edge) drawCircle(INK, 3.dp.toPx(), spot(s.toFloat()))
    ant(spot(gone.coerceAtMost(round)))
}

private fun DrawScope.ant(c: Offset) {
    val r = 3.5.dp.toPx(); val black = Color(0xFF3E2723)
    for (x in -1..1) for (side in listOf(-1, 1)) drawLine(black, c + Offset(x * r * 1.2f, 0f), c + Offset(x * r * 1.8f, side * r * 2f), 1.2.dp.toPx(), StrokeCap.Round)
    drawCircle(black, r * 1.25f, c - Offset(r * 1.7f, 0f)); drawCircle(black, r, c); drawCircle(black, r * 1.1f, c + Offset(r * 1.7f, 0f))
}

/** The planets or a growing plant. A hidden one is a question mark until it is found, and then it grows into its place. */
@Composable
internal fun StagesView(s: Stages, solved: Boolean) {
    val at = if (s.hidden < 0) 1f else shown(remembered(s), solved, 700)
    val planets = s.row == StageRow.PLANETS; val each = if (planets) 4 else 3
    Column(
        Modifier.widthIn(max = 380.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (planets) SPACE else Color(0xFFE1F5FE)).padding(horizontal = 6.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        s.row.names.indices.chunked(each).forEachIndexed { r, line ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The Sun stands before the first one, and an arrow shows where the row goes on.
                if (planets) Box(Modifier.size(34.dp, 64.dp), contentAlignment = Alignment.Center) { if (r == 0) Canvas(Modifier.size(34.dp, 64.dp)) { sun() } else Text("➔", color = Color.White, fontSize = 18.sp) }
                line.forEach { n ->
                    val open = n != s.hidden
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height(if (planets) 54.dp else 80.dp), contentAlignment = Alignment.Center) {
                            Canvas(Modifier.fillMaxWidth().height(if (planets) 54.dp else 80.dp)) {
                                if (planets) stars(n) else ground()
                                val grown = if (open) 1f else at
                                if (grown > 0f) scale(grown, if (planets) center else Offset(center.x, size.height * GROUND)) { if (planets) planet(n) else plant(n) }
                            }
                            if (!open && at == 0f) Box(Modifier.size(38.dp).background(Color(0xFFFFD54F), RoundedCornerShape(19.dp)), contentAlignment = Alignment.Center) { Text("?", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = INK) }
                        }
                        // In a question only the neighbours have their names, so that the answer is not found by leaving the others out.
                        val told = s.hidden < 0 || n == s.hidden - 1 || n == s.hidden && at > 0f
                        Text(if (told) s.row.names[n] else "${n + 1}", fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1, color = if (planets) Color.White else INK)
                    }
                }
            }
        }
    }
}

/** [shown] starts again for another figure, so the same row gets the same one. */
@Composable
private fun remembered(s: Stages) = remember(s) { Figure(stages = s, spoken = "") }

private fun DrawScope.sun() {
    // Only its edge is seen: it is far too big for the picture.
    val c = Offset(-size.height * .32f, center.y)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF59D), Color(0xFFFFB300), Color(0x00FF8F00)), c, size.height * .82f), size.height * .82f, c)
}

private fun DrawScope.stars(n: Int) = listOf(.12f to .2f, .85f to .75f, .7f to .1f, .2f to .9f).forEachIndexed { i, (x, y) ->
    drawCircle(Color.White.copy(alpha = .35f + .15f * ((i + n) % 3)), (.8f + (i + n) % 2 * .5f).dp.toPx(), Offset(((x + n * .17f) % 1f) * size.width, y * size.height))
}

/** Bigger and smaller like the real ones, but not to scale: then the small ones could not be seen. */
private fun DrawScope.planet(n: Int) {
    val r = listOf(6f, 10f, 10.5f, 8f, 25f, 18f, 14f, 14f)[n].dp.toPx(); val c = center
    val (light, dark) = listOf(0xFFCFD8DC to 0xFF78909C, 0xFFFFE0B2 to 0xFFD49A4A, 0xFF64B5F6 to 0xFF1565C0, 0xFFFF8A65 to 0xFFBF360C, 0xFFFFE0B2 to 0xFFB07B4F, 0xFFFFECB3 to 0xFFC9A04E, 0xFFB2EBF2 to 0xFF4DB6C4, 0xFF7C9CFF to 0xFF2A3EB1)[n].let { (a, b) -> Color(a) to Color(b) }
    val ball = Path().apply { addOval(Rect(c, r)) }
    fun ring(front: Boolean) = rotate(-18f, c) {
        for ((wide, color) in listOf(2.05f to Color(0xFFE6CF9A), 1.65f to Color(0xFFB89B63)))
            drawArc(color, if (front) 0f else 180f, 180f, false, Offset(c.x - r * wide, c.y - r * wide * .3f), Size(2 * r * wide, 2 * r * wide * .3f), style = Stroke(r * .17f))
    }
    if (n == 5) ring(false)
    drawPath(ball, Brush.radialGradient(listOf(light, dark), c - Offset(r * .4f, r * .4f), r * 1.5f))
    clipPath(ball) {
        fun belt(y: Float, high: Float, color: Color) = drawRect(color, Offset(c.x - r, c.y + r * y), Size(2 * r, r * high))
        fun spot(x: Float, y: Float, w: Float, h: Float, color: Color) = drawOval(color, Offset(c.x + r * (x - w), c.y + r * (y - h)), Size(2 * r * w, 2 * r * h))
        when (n) {
            0 -> { spot(-.3f, .1f, .2f, .2f, dark); spot(.35f, -.35f, .16f, .16f, dark); spot(.3f, .5f, .2f, .16f, dark) }
            1 -> { belt(-.35f, .2f, Color(0x55FFFFFF)); belt(.2f, .25f, Color(0x44FFFFFF)) }
            2 -> { spot(-.35f, -.25f, .4f, .35f, LEAF); spot(.4f, .3f, .32f, .42f, LEAF); spot(-.2f, .6f, .22f, .22f, LEAF); belt(-1f, .2f, Color.White); belt(.85f, .2f, Color.White); spot(.25f, -.4f, .4f, .09f, Color(0xCCFFFFFF)) }
            3 -> { spot(.2f, .2f, .45f, .18f, Color(0x66902000)); belt(-1f, .22f, Color(0xFFFFF3E0)) }
            4 -> { listOf(-.65f to .16f, -.28f to .22f, .2f to .2f, .62f to .14f).forEach { (y, high) -> belt(y, high, Color(0x99A1662F)) }; spot(.38f, .3f, .26f, .15f, Color(0xFFD84315)) }
            5 -> { belt(-.45f, .18f, Color(0x55A1762F)); belt(.1f, .16f, Color(0x55A1762F)) }
            7 -> { spot(-.25f, .1f, .28f, .13f, Color(0xFF1A2A80)); spot(.3f, -.4f, .3f, .06f, Color(0xAAFFFFFF)) }
        }
        // The side that is turned away from the Sun is darker.
        drawPath(ball, Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent, Color(0x66000022)), c.x - r, c.x + r))
    }
    if (n == 5) ring(true)
}

private const val GROUND = .6f

private fun DrawScope.ground() {
    drawRect(Brush.verticalGradient(listOf(SOIL, Color(0xFF6D4C41)), size.height * GROUND, size.height), Offset(0f, size.height * GROUND), Size(size.width, size.height * (1 - GROUND)))
}

/** Six pictures of the same plant. The seed lies in the ground, so the roots go down from it and the stem goes up. */
private fun DrawScope.plant(n: Int) {
    val u = size.height / 100; val x = center.x; val top = size.height * GROUND; val seed = Offset(x, top + 12 * u)
    fun line(color: Color, wide: Float, vararg p: Pair<Float, Float>) = drawPath(Path().apply { moveTo(x + p[0].first * u, top + p[0].second * u); cubicTo(x + p[1].first * u, top + p[1].second * u, x + p[2].first * u, top + p[2].second * u, x + p[3].first * u, top + p[3].second * u) }, color, style = Stroke(wide * u, cap = StrokeCap.Round))
    fun leaf(y: Float, side: Int, long: Float) = drawPath(Path().apply {
        moveTo(x, top - y * u); quadraticBezierTo(x + side * long * .4f * u, top - (y + long * .75f) * u, x + side * long * u, top - (y + long * .45f) * u); quadraticBezierTo(x + side * long * .7f * u, top - (y - long * .15f) * u, x, top - y * u); close()
    }, LEAF)
    if (n >= 1) {
        val root = Color(0xFFFFE0B2)
        line(root, 3f, 0f to 14f, 2f to 20f, -3f to 26f, 0f to 36f)
        if (n >= 2) { line(root, 2f, 0f to 20f, -4f to 22f, -8f to 24f, -13f to 30f); line(root, 2f, 0f to 22f, 4f to 24f, 9f to 26f, 14f to 32f) }
        if (n >= 3) { line(root, 2f, 0f to 17f, -8f to 18f, -14f to 18f, -20f to 24f); line(root, 2f, 0f to 18f, 8f to 18f, 14f to 19f, 21f to 23f) }
    }
    val tall = listOf(0f, 0f, 16f, 34f, 40f, 40f)[n]
    if (tall > 0) line(STEM, 3.4f, 0f to 12f, 1f to 0f, -1f to -tall / 2, 0f to -tall)
    if (n < 4) rotate(-20f, seed) { drawOval(Color(0xFF5D4037), seed - Offset(8 * u, 5.5f * u), Size(16 * u, 11 * u)); drawOval(Color(0xFFA1887F), seed - Offset(5 * u, 3.5f * u), Size(6 * u, 3 * u)) }
    if (n == 2) { leaf(15f, -1, 11f); leaf(15f, 1, 11f) }
    if (n >= 3) { leaf(8f, -1, 18f); leaf(13f, 1, 18f) }
    if (n == 3) { leaf(24f, -1, 14f); leaf(27f, 1, 13f); leaf(33f, -1, 9f); leaf(33f, 1, 9f) }
    val head = Offset(x, top - 44 * u)
    if (n == 4) { for (i in 0 until 8) rotate(i * 45f, head) { drawOval(Color(0xFFFF80AB), head - Offset(4 * u, 14 * u), Size(8 * u, 12 * u)) }; drawCircle(Color(0xFFFFCA28), 5.5f * u, head) }
    if (n == 5) {
        val fruit = Path().apply { addOval(Rect(head, 13 * u)) }
        drawPath(fruit, Color(0xFFE53935)); clipPath(fruit) { drawCircle(Color(0xFFFFCDD2), 9.5f * u, head) }
        for (i in 0 until 5) rotate(i * 72f, head) { drawOval(Color(0xFF5D4037), head - Offset(1.6f * u, 7.5f * u), Size(3.2f * u, 5 * u)) }
    }
}
