package com.example.kidstracer.features.learning

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

/** How the pieces of a geometry picture move. All places are in a picture that is 1 wide and 1 high, and every move goes from 0 to 1. */
object ShapeMoves {
    /** Piece number [piece] of [f] on its way: at 0 the pieces stand apart, at 1 they touch. */
    fun pushed(f: Figure, piece: Int, at: Float): List<Pt> {
        val s = f.push ?: return f.shapes[piece]
        val k = (at * 3 - 2) * if (piece == 0) 1 else -1
        return f.shapes[piece].map { Pt(it.x + s.x * k, it.y + s.y * k) }
    }

    /** The two parts of [shape] on both sides of the line through [a] and [b]. */
    fun halves(shape: List<Pt>, a: Pt, b: Pt): Pair<List<Pt>, List<Pt>> = part(shape, a, b, 1) to part(shape, a, b, -1)

    /** [half] while it folds over the line through [a] and [b]. Seen from above, it gets narrow and then lies on the other side. */
    fun folded(half: List<Pt>, a: Pt, b: Pt, at: Float): List<Pt> {
        val dx = b.x - a.x; val dy = b.y - a.y; val l = dx * dx + dy * dy; val turn = cos(PI * at).toFloat()
        return half.map { p ->
            val t = ((p.x - a.x) * dx + (p.y - a.y) * dy) / l; val fx = a.x + t * dx; val fy = a.y + t * dy
            Pt(fx + (p.x - fx) * turn, fy + (p.y - fy) * turn)
        }
    }

    /** The place on the edge of [shape] after the part [at] of one walk round it. Every side takes the same time, so that sides can be counted. */
    fun walk(shape: List<Pt>, at: Float): Pt {
        val far = at.coerceIn(0f, 1f) * shape.size; val i = far.toInt().coerceAtMost(shape.size - 1); val t = far - i
        val a = shape[i]; val b = shape[(i + 1) % shape.size]
        return Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
    }

    /** Where each loose dot of [p] goes when they are dealt out one by one: the plate and the place on it. Null for a dot that is left over. */
    fun deal(p: Plates): List<Pair<Int, Pair<Int, Int>>?> { val each = p.loose / p.count; val places = plateDots(each); return List(p.loose) { i -> if (i < each * p.count) i % p.count to places[i / p.count] else null } }

    fun size(shape: List<Pt>): Float = abs(shape.indices.sumOf { i -> val a = shape[i]; val b = shape[(i + 1) % shape.size]; (a.x * b.y - b.x * a.y).toDouble() }.toFloat()) / 2

    private fun part(shape: List<Pt>, a: Pt, b: Pt, side: Int): List<Pt> {
        fun of(p: Pt) = side * ((b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x)) / hypot(b.x - a.x, b.y - a.y)
        val out = ArrayList<Pt>()
        for (i in shape.indices) {
            val p = shape[i]; val q = shape[(i + 1) % shape.size]; val dp = of(p); val dq = of(q)
            if (dp >= -EDGE) out += p
            if (dp > EDGE && dq < -EDGE || dp < -EDGE && dq > EDGE) { val t = dp / (dp - dq); out += Pt(p.x + (q.x - p.x) * t, p.y + (q.y - p.y) * t) }
        }
        return out
    }
    private const val EDGE = 1e-4f
}
