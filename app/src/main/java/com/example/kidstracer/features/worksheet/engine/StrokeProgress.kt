package com.example.kidstracer.features.worksheet.engine

import com.example.kidstracer.features.worksheet.data.Glyph
import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.data.StrokePath
import kotlin.math.hypot

/**
 * Tracks a child's finger against one glyph, stroke by stroke, in stroke units (0..100).
 *
 * A stroke is sampled into guide points. Touches only "pick up" guide points near the
 * frontier (the first point not yet covered), so scribbling over the end first or going
 * the wrong way does not complete the stroke. A stroke is done when [DONE_FRACTION] of
 * its points are covered and the last point has been reached.
 */
class StrokeProgress(private val glyph: Glyph, private val tolerance: Float = 9f) {

    private val guides: List<List<Pt>> = glyph.strokes.map { StrokePath.resample(it.polyline, SPACING) }
    private val covered: List<BooleanArray> = guides.map { BooleanArray(it.size) }

    var strokeIndex = 0
        private set

    val strokeCount: Int get() = guides.size
    val isComplete: Boolean get() = strokeIndex >= guides.size

    /** 0..1 for the stroke being traced (1 when everything is complete). */
    val currentFraction: Float
        get() = if (isComplete) 1f else covered[strokeIndex].count { it }.toFloat() / covered[strokeIndex].size

    /** Feed a finger position. Returns true when this touch finished a stroke. */
    fun touch(x: Float, y: Float): Boolean {
        if (isComplete) return false
        val g = guides[strokeIndex]
        val c = covered[strokeIndex]
        var frontier = c.indexOfFirst { !it }
        if (frontier < 0) frontier = c.size
        // Only look a few points ahead of the frontier: forces the right direction.
        val limit = minOf(g.size - 1, frontier + LOOKAHEAD)
        for (i in frontier..limit) {
            if (hypot(g[i].x - x, g[i].y - y) <= tolerance) c[i] = true
        }
        // Fill any gaps left by fast finger movement between covered points.
        val last = c.indexOfLast { it }
        for (i in 0 until last) c[i] = true

        val done = c.count { it }.toFloat() / c.size >= DONE_FRACTION && c.last()
        if (done) {
            strokeIndex++
            return true
        }
        return false
    }

    fun reset() {
        covered.forEach { it.fill(false) }
        strokeIndex = 0
    }

    private companion object {
        const val SPACING = 3f
        const val LOOKAHEAD = 5
        const val DONE_FRACTION = 0.9f
    }
}
