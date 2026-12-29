package com.example.kidstracer.features.worksheet.engine

import com.example.kidstracer.features.worksheet.data.Glyph
import com.example.kidstracer.features.worksheet.data.Pt
import kotlin.math.hypot

/** Shows how a letter is written: one stroke after the other, each from its start to its end, at an even, slow pace. */
class WritingDemo(glyph: Glyph, private val unitsPerSecond: Float = 70f) {
    /** What is written so far, and where the pen is. */
    class Shown(val lines: List<List<Pt>>, val pen: Pt)

    private class Part(val line: List<Pt>, val from: Long, val ms: Long)

    private val parts: List<Part>
    /** How long the whole letter takes. */
    val totalMs: Long

    init {
        var t = 0L
        parts = glyph.strokes.map { s ->
            val line = s.polyline
            val ms = maxOf(SHORTEST_MS, (length(line) / unitsPerSecond * 1000).toLong())
            Part(line, t, ms).also { t += ms + REST_MS }
        }
        totalMs = t
    }

    fun at(ms: Long): Shown {
        val now = parts.last { it.from <= maxOf(0L, ms) }
        val written = part(now.line, ((ms - now.from).toFloat() / now.ms).coerceIn(0f, 1f))
        return Shown(parts.takeWhile { it !== now }.map { it.line } + listOf(written), written.last())
    }

    private fun part(line: List<Pt>, share: Float): List<Pt> {
        var left = length(line) * share
        val out = mutableListOf(line.first())
        for (i in 1 until line.size) {
            val a = line[i - 1]; val b = line[i]; val d = hypot(b.x - a.x, b.y - a.y)
            if (d >= left) { if (d > 0f) out += Pt(a.x + (b.x - a.x) * left / d, a.y + (b.y - a.y) * left / d); return out }
            out += b; left -= d
        }
        return out
    }

    private fun length(l: List<Pt>): Float { var s = 0f; for (i in 1 until l.size) s += hypot(l[i].x - l[i - 1].x, l[i].y - l[i - 1].y); return s }

    private companion object {
        const val SHORTEST_MS = 300L
        /** The pen is lifted between two strokes. */
        const val REST_MS = 350L
    }
}
