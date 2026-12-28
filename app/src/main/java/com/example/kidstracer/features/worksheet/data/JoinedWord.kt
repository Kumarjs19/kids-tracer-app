package com.example.kidstracer.features.worksheet.data

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Writes a cursive word the way a child is taught to: the small letters are one line without lifting the finger,
 * and the dots and crosses come after the whole word. A capital stands on its own in front of them.
 * It is built from the single cursive letters, so there is one drawing of each letter to look after.
 */
object JoinedWord {
    const val WORD = "word"

    /** Joined letters sit closer than single ones: this is the smallest space between the bodies of two letters. */
    private const val CLEAR = 7f
    private const val JOIN = 13f
    private const val LOW = 52f

    /** Letters drawn without a lead-in, because they start at the top of their round part. */
    private val LEAD_IN = mapOf('g' to "M 24 56 C 30 44 42 36 58 36", 'q' to "M 24 56 C 30 44 42 36 56 36")

    /** [letters] are cursive glyphs and [plain] gives the ordinary letter behind each one. */
    fun of(letters: List<Glyph>, plain: (Char) -> Char): Glyph {
        val line = ArrayList<Segment>()
        val strokes = ArrayList<List<Segment>>()
        val later = ArrayList<List<Segment>>()
        var end: Pt? = null
        var right = 0f
        for (g in letters) {
            val letter = plain(g.ch)
            if (letter.isUpperCase()) {
                if (line.isNotEmpty()) { strokes += line.toList(); line.clear(); end = null }
                val dx = if (strokes.isEmpty()) -g.minX else right + CLEAR - g.minX
                g.strokes.forEach { strokes += it.segments.map { s -> s.moved(dx) } }
                right = g.maxX + dx
                continue
            }
            val first = g.strokes.first().segments.let { s ->
                LEAD_IN[letter]?.let { StrokePath.parse(it) + s.drop(1) } ?: s
            }
            val from = end
            val dx: Float
            if (from == null) {
                dx = if (strokes.isEmpty()) -g.minX else right + CLEAR - minOf(g.minX, first.start.x)
                line += first.map { it.moved(dx) }
            } else {
                // The last letter's way out is this letter's way in, so the lead-in starts where that one stopped.
                // The loop of an e needs its low start, so after a high join (oe, be) the line dips to it.
                val cut = trimmed(first, if (letter == 'e') max(from.y, LOW) else from.y)
                dx = from.x + max(0f, (if (cut.start.y > from.y + 1f) JOIN else abs(cut.start.y - from.y) * 0.6f)) - cut.start.x
                val to = cut.start.let { Pt(it.x + dx, it.y) }
                // It leaves level and arrives in the direction the next letter sets off in, so there is no corner.
                if (to != from) line += (to.x - from.x).let { w ->
                    val next = StrokePath.flatten(cut)[1]
                    val a = Math.toRadians(StrokePath.angleDeg(cut.start, next).toDouble())
                    Segment.CubicTo(Pt(from.x + w * 0.45f, from.y), Pt(to.x - w * 0.5f * cos(a).toFloat(), to.y - w * 0.5f * sin(a).toFloat()), to)
                }
                line += cut.drop(1).map { it.moved(dx) }
            }
            g.strokes.drop(1).forEach { later += it.segments.map { s -> s.moved(dx) } }
            end = line.end
            right = max(right, g.maxX + dx)
        }
        if (line.isNotEmpty()) strokes += line.toList()
        strokes += later
        return Glyph(
            id = "cursive_word_" + letters.joinToString("") { plain(it.ch).toString() }, ch = letters.first().ch,
            category = WORD, heightClass = "full_height", wordCue = "",
            strokes = strokes.mapIndexed { i, s ->
                val poly = StrokePath.flatten(s)
                Stroke(i + 1, s, poly.first(), poly.last(), StrokePath.angleDeg(poly[poly.size - 2], poly.last()))
            },
        )
    }

    private val List<Segment>.start: Pt get() = (first() as Segment.MoveTo).p
    private val List<Segment>.end: Pt get() = last().to

    /** The path without the part of its first upward curve that lies below [y]. */
    private fun trimmed(path: List<Segment>, y: Float): List<Segment> {
        val c = path[1] as? Segment.CubicTo ?: return path
        val p0 = path.start
        if (p0.y <= y || c.p.y >= y) return path
        var lo = 0f; var hi = 1f
        repeat(20) { val t = (lo + hi) / 2; if (at(p0, c, t).y > y) lo = t else hi = t }
        // The later part of the curve, cut at t (de Casteljau).
        val t = hi
        fun mix(a: Pt, b: Pt) = Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
        val bc = mix(c.c1, c.c2); val cd = mix(c.c2, c.p)
        return listOf(Segment.MoveTo(at(p0, c, t)), Segment.CubicTo(mix(bc, cd), cd, c.p)) + path.drop(2)
    }

    private fun at(p0: Pt, c: Segment.CubicTo, t: Float): Pt {
        val u = 1 - t
        fun f(a: Float, b: Float, d: Float, e: Float) = u * u * u * a + 3 * u * u * t * b + 3 * u * t * t * d + t * t * t * e
        return Pt(f(p0.x, c.c1.x, c.c2.x, c.p.x), f(p0.y, c.c1.y, c.c2.y, c.p.y))
    }
}
