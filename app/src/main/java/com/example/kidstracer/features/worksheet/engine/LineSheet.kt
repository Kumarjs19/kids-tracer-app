package com.example.kidstracer.features.worksheet.engine

import com.example.kidstracer.features.worksheet.data.Glyph
import com.example.kidstracer.features.worksheet.data.GlyphLibrary
import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.data.Stroke

/**
 * A sentence on ruled lines, as large as the room allows. Words stay whole, and between two of them is a clear space.
 * [whole] is all of it as one shape, so that it is followed stroke by stroke like a single letter.
 */
class LineSheet private constructor(val whole: Glyph, val rows: Int, /** Width in stroke units. */ val wide: Float, /** Size of one stroke unit, in the unit that the room was given in. */ val unit: Float) {
    /** The top of row number [n], in stroke units. A row is [ROW] units high. */
    fun top(n: Int): Float = EDGE + n * ROW
    val high: Float get() = EDGE + rows * ROW

    companion object {
        const val ROW = 112f
        /** Above the first row, for the red dot of a tall letter. */
        const val EDGE = 8f
        private const val SIDE = 6f

        fun of(text: String, library: GlyphLibrary, width: Float, height: Float, largest: Float, smallest: Float): LineSheet? {
            val words = text.split(' ').filter { it.isNotEmpty() }
            val space = library.glyph(' ')?.advance ?: return null
            if (words.isEmpty() || words.any { w -> w.any { library.glyph(it) == null } } || width <= 0f || height <= 0f) return null
            fun long(w: String) = library.shapes(w).sumOf { it.advance.toDouble() }.toFloat()
            fun wrap(wide: Float): List<List<String>>? {
                val rows = mutableListOf(mutableListOf<String>()); var x = 0f
                for (w in words) {
                    val l = long(w); if (l > wide) return null
                    if (x > 0f && x + space + l > wide) { rows += mutableListOf<String>(); x = 0f }
                    x += l + if (x > 0f) space else 0f
                    rows.last() += w
                }
                return rows
            }
            var unit = largest; var rows: List<List<String>>? = null
            while (true) {
                rows = wrap(width / unit - 2 * SIDE)
                if (rows != null && (EDGE + rows.size * ROW) * unit <= height || unit <= smallest) break
                unit = maxOf(smallest, unit * .96f)
            }
            // The longest word sets the size when even the smallest one is too large for it.
            if (rows == null) { unit = width / (words.maxOf(::long) + 2 * SIDE); rows = wrap(width / unit - 2 * SIDE + .5f) ?: return null }
            val strokes = mutableListOf<Stroke>()
            rows.forEachIndexed { r, line ->
                var x = SIDE; val y = EDGE + r * ROW
                line.forEachIndexed { n, w ->
                    if (n > 0) x += space
                    for (g in library.shapes(w)) { g.strokes.forEach { strokes += it.moved(x + g.originX, y, strokes.size + 1) }; x += g.advance }
                }
            }
            return LineSheet(Glyph("line", '\uE1FF', "line", "line", "", strokes), rows.size, width / unit, unit)
        }

        private fun Stroke.moved(dx: Float, dy: Float, order: Int): Stroke {
            fun Pt.by() = Pt(x + dx, y + dy)
            return Stroke(order, segments.map { it.moved(dx, dy) }, start.by(), end.by(), arrowAngleDeg)
        }
    }
}
