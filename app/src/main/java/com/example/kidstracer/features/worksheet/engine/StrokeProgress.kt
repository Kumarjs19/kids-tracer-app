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
 *
 * Covering the points is not enough on its own, because a scribble over the whole box covers
 * everything. The finger must also have spent most of its journey near the stroke and not have
 * travelled much further than the stroke is long. The limits are generous, for small wobbly hands.
 */
class StrokeProgress(private val glyph: Glyph, private val tolerance: Float = 10f) {

    private val guides: List<List<Pt>> = glyph.strokes.map { StrokePath.resample(it.polyline, SPACING) }
    private val covered: List<BooleanArray> = guides.map { BooleanArray(it.size) }

    var strokeIndex = 0
        private set

    val strokeCount: Int get() = guides.size
    val isComplete: Boolean get() = strokeIndex >= guides.size

    /** The part of the current stroke that has been followed so far, so a child who lifts the finger half way sees where to go on. */
    val followed: List<Pt>
        get() = if (isComplete) emptyList() else guides[strokeIndex].take(covered[strokeIndex].indexOfLast { it } + 1)

    /** 0..1 for the stroke being traced (1 when everything is complete). */
    val currentFraction: Float
        get() = if (isComplete) 1f else covered[strokeIndex].count { it }.toFloat() / covered[strokeIndex].size

    /** How far the finger has travelled on the current stroke, and how much of that was near it. */
    private var travelled = 0f
    private var travelledNear = 0f

    /** Distance covered in this drag while still looking for the start of the current stroke. */
    private var wander = 0f

    /** Once a drag has turned into a scribble, the rest of it counts for nothing until the finger lifts. */
    private var dead = false

    /** True when the last attempt was a scribble and was wiped, so the screen can say "try again" kindly. */
    var scribbled = false
        private set

    /** How many scribbles have been wiped, so the recorded finger path can be dropped with them. */
    var scribbles = 0
        private set

    private var lastX = Float.NaN
    private var lastY = Float.NaN

    /** Call when the finger goes down (or lifts) so the next drag does not join to an old point. */
    fun beginDrag() {
        lastX = Float.NaN; lastY = Float.NaN
        // An untidy unfinished stroke is wiped when the finger lifts, so it cannot spoil a careful second try.
        if (!isComplete && isScribble()) wipeScribble()
        dead = false; wander = 0f
    }

    private fun isScribble(): Boolean {
        val c = covered[strokeIndex]
        if (travelled < MIN_JUDGED) return false
        val done = c.count { it } * SPACING
        return travelledNear / travelled < MIN_NEAR || travelled > done * MAX_DETOUR + SLACK
    }

    private fun wipeScribble() {
        covered[strokeIndex].fill(false)
        forgetTravel()
        scribbled = true
        scribbles++
        dead = true
    }

    private fun forgetTravel() { travelled = 0f; travelledNear = 0f }

    /** Counts a small movement ending at ([x], [y]). Until the child reaches the stroke's start only [wander] counts. */
    private fun travel(x: Float, y: Float, length: Float) {
        if (isComplete || dead) return
        if (covered[strokeIndex].none { it }) {
            wander += length
            if (wander > MAX_WANDER) wipeScribble()
            return
        }
        travelled += length
        if (guides[strokeIndex].any { hypot(it.x - x, it.y - y) <= tolerance * NEAR }) travelledNear += length
    }

    /**
     * Feed a finger position from a drag. Touch events arrive sparsely when a child swipes
     * quickly, so the straight line from the previous event is walked in small steps.
     * Returns true when this movement finished a stroke.
     */
    fun drag(x: Float, y: Float): Boolean {
        var finished = false
        if (!lastX.isNaN()) {
            val dist = hypot(x - lastX, y - lastY)
            val steps = (dist / STEP).toInt()
            for (i in 1..steps) {
                val t = i * STEP / dist
                travel(lastX + (x - lastX) * t, lastY + (y - lastY) * t, STEP)
                if (touch(lastX + (x - lastX) * t, lastY + (y - lastY) * t)) finished = true
            }
            travel(x, y, dist - steps * STEP)
        }
        if (touch(x, y)) finished = true
        lastX = x; lastY = y
        return finished
    }

    /** Feed a single finger position. Returns true when this touch finished a stroke. */
    fun touch(x: Float, y: Float): Boolean {
        if (isComplete || dead) return false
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
            if (isScribble()) { wipeScribble(); return false }
            forgetTravel()
            wander = 0f
            scribbled = false
            strokeIndex++
            return true
        }
        return false
    }

    /**
     * Takes back the stroke in progress, or the last finished stroke if nothing is in progress.
     * Returns false when there is nothing to undo.
     */
    fun undo(): Boolean {
        beginDrag()
        forgetTravel()
        scribbled = false
        if (!isComplete && covered[strokeIndex].any { it }) { covered[strokeIndex].fill(false); return true }
        if (strokeIndex == 0) return false
        strokeIndex--
        covered[strokeIndex].fill(false)
        return true
    }

    private var savedIndex = 0
    private var savedCovered: List<BooleanArray>? = null

    /** Remember where the child is, when a new drag starts. */
    fun checkpoint() { savedIndex = strokeIndex; savedCovered = covered.map { it.copyOf() } }

    /** Forget a drag that turned out to be a pinch: coverage goes back to the last [checkpoint]. */
    fun rollback() {
        val s = savedCovered ?: return
        s.forEachIndexed { i, a -> a.copyInto(covered[i]) }
        strokeIndex = savedIndex
        forgetTravel()
        beginDrag()
    }

    fun reset() {
        covered.forEach { it.fill(false) }
        strokeIndex = 0
        forgetTravel()
        scribbled = false
    }

    private companion object {
        const val SPACING = 3f
        const val LOOKAHEAD = 8
        const val STEP = 3f
        const val DONE_FRACTION = 0.9f

        /** Starting values for the pilot, not validated with children yet. */
        const val NEAR = 1.4f
        const val MIN_NEAR = 0.6f
        const val MAX_DETOUR = 2f
        const val SLACK = 25f
        /** Shorter journeys (a dot, a first touch) are too small to judge. */
        const val MIN_JUDGED = 30f
        /** Further than any hop from the end of one stroke to the start of the next. */
        const val MAX_WANDER = 150f
    }
}
