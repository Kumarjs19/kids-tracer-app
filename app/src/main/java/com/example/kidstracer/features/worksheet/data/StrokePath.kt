package com.example.kidstracer.features.worksheet.data

import kotlin.math.atan2
import kotlin.math.hypot

/** A point in the 0..100 stroke-data coordinate system. */
data class Pt(val x: Float, val y: Float)

sealed class Segment {
    /** Where this piece of the path ends. */
    abstract val to: Pt
    abstract fun moved(dx: Float, dy: Float = 0f): Segment

    data class MoveTo(val p: Pt) : Segment() {
        override val to get() = p
        override fun moved(dx: Float, dy: Float) = MoveTo(p.by(dx, dy))
    }
    data class LineTo(val p: Pt) : Segment() {
        override val to get() = p
        override fun moved(dx: Float, dy: Float) = LineTo(p.by(dx, dy))
    }
    data class CubicTo(val c1: Pt, val c2: Pt, val p: Pt) : Segment() {
        override val to get() = p
        override fun moved(dx: Float, dy: Float) = CubicTo(c1.by(dx, dy), c2.by(dx, dy), p.by(dx, dy))
    }

    protected fun Pt.by(dx: Float, dy: Float) = Pt(x + dx, y + dy)
}

/** Target-agnostic drawing surface so one path can feed android.graphics.Path and Compose Path. */
interface PathSink {
    fun moveTo(x: Float, y: Float)
    fun lineTo(x: Float, y: Float)
    fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float)
}

/**
 * Parses the tiny SVG subset used by kidstracer_stroke_data.json: absolute M, L, C and Q only (Q is stored as the identical cubic).
 * Anything else throws, so a bad data file is caught in tests rather than drawn wrongly.
 */
object StrokePath {
    private val TOKEN = Regex("[MLCQ]|-?\\d+(?:\\.\\d+)?")

    fun parse(d: String): List<Segment> {
        val tokens = TOKEN.findAll(d).map { it.value }.toList()
        val leftover = d.replace(TOKEN, "").replace(Regex("[\\s,]"), "")
        require(leftover.isEmpty()) { "Unsupported path syntax: '$leftover' in '$d'" }
        val out = ArrayList<Segment>()
        var i = 0
        fun num(): Float {
            require(i < tokens.size) { "Path ended early: $d" }
            return tokens[i++].toFloat()
        }
        fun pt() = Pt(num(), num())
        var cur = Pt(0f, 0f)
        while (i < tokens.size) {
            when (val cmd = tokens[i++]) {
                "M" -> { cur = pt(); out += Segment.MoveTo(cur) }
                "L" -> { cur = pt(); out += Segment.LineTo(cur) }
                "C" -> { val a = pt(); val b = pt(); cur = pt(); out += Segment.CubicTo(a, b, cur) }
                "Q" -> {
                    // A quadratic curve is exactly a cubic whose control points sit 2/3 of the way to q.
                    val q = pt(); val e = pt()
                    out += Segment.CubicTo(
                        Pt(cur.x + 2f / 3f * (q.x - cur.x), cur.y + 2f / 3f * (q.y - cur.y)),
                        Pt(e.x + 2f / 3f * (q.x - e.x), e.y + 2f / 3f * (q.y - e.y)),
                        e,
                    )
                    cur = e
                }
                else -> error("Expected a command but found '$cmd' in '$d'")
            }
        }
        require(out.isNotEmpty() && out.first() is Segment.MoveTo) { "Path must start with M: $d" }
        return out
    }

    /** Replays [segments] into [sink], mapping (x, y) -> (ox + x*sx, oy + y*sy). */
    fun emit(segments: List<Segment>, sink: PathSink, sx: Float, sy: Float, ox: Float, oy: Float) {
        for (s in segments) when (s) {
            is Segment.MoveTo -> sink.moveTo(ox + s.p.x * sx, oy + s.p.y * sy)
            is Segment.LineTo -> sink.lineTo(ox + s.p.x * sx, oy + s.p.y * sy)
            is Segment.CubicTo -> sink.cubicTo(
                ox + s.c1.x * sx, oy + s.c1.y * sy,
                ox + s.c2.x * sx, oy + s.c2.y * sy,
                ox + s.p.x * sx, oy + s.p.y * sy,
            )
        }
    }

    /** Dense polyline of the path (curves sampled [curveSteps] times). */
    fun flatten(segments: List<Segment>, curveSteps: Int = 16): List<Pt> {
        val pts = ArrayList<Pt>()
        var cur = Pt(0f, 0f)
        for (s in segments) when (s) {
            is Segment.MoveTo -> { cur = s.p; pts += cur }
            is Segment.LineTo -> { cur = s.p; pts += cur }
            is Segment.CubicTo -> {
                for (k in 1..curveSteps) {
                    val t = k / curveSteps.toFloat()
                    val u = 1 - t
                    val x = u * u * u * cur.x + 3 * u * u * t * s.c1.x + 3 * u * t * t * s.c2.x + t * t * t * s.p.x
                    val y = u * u * u * cur.y + 3 * u * u * t * s.c1.y + 3 * u * t * t * s.c2.y + t * t * t * s.p.y
                    pts += Pt(x, y)
                }
                cur = s.p
            }
        }
        return pts
    }

    /** Points re-sampled so neighbours are about [spacing] units apart (used for trace checking). */
    fun resample(poly: List<Pt>, spacing: Float): List<Pt> {
        if (poly.size < 2) return poly
        val out = ArrayList<Pt>()
        out += poly.first()
        var carry = 0f
        for (i in 1 until poly.size) {
            val a = poly[i - 1]
            val b = poly[i]
            val len = hypot(b.x - a.x, b.y - a.y)
            if (len == 0f) continue
            var d = spacing - carry
            while (d <= len) {
                val t = d / len
                out += Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
                d += spacing
            }
            carry = len - (d - spacing)
        }
        if (out.last() != poly.last()) out += poly.last()
        return out
    }

    /** The point [far] units along [poly] after the point nearest to [from], or its end if that comes sooner, and the way the line goes there. */
    fun ahead(poly: List<Pt>, from: Pt, far: Float): Pair<Pt, Pt>? {
        val line = resample(poly, 1f)
        if (line.size < 8) return null   // a dot goes nowhere
        val at = line.indices.minByOrNull { hypot(line[it].x - from.x, line[it].y - from.y) } ?: return null
        val tip = minOf(at + far.toInt(), line.lastIndex)
        val a = line[maxOf(0, tip - 4)]; val b = line[minOf(line.lastIndex, tip + 2)]
        val len = hypot(b.x - a.x, b.y - a.y)
        return if (tip <= at || len < 1f) null else line[tip] to Pt((b.x - a.x) / len, (b.y - a.y) / len)
    }

    fun angleDeg(from: Pt, to: Pt): Float =
        Math.toDegrees(atan2((to.y - from.y).toDouble(), (to.x - from.x).toDouble())).toFloat()
}
