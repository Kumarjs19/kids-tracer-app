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
 *
 * The finger must also move the way the stroke goes. Which way it moves is only known after a little distance, so the
 * first touches of a drag wait in [waiting] until then.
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

    /** One way to read where the finger is on the current stroke: at guide point [at], having come from [first] and been as low as [low]. */
    private class Trail(val at: Int, val first: Int, val low: Int, val steps: Int)

    /** Usually one. Two where the stroke crosses itself or runs back over itself. */
    private var trails = emptyList<Trail>()
    /** Steps since the finger was last near the stroke. */
    private var missed = 0
    /** Touches from before it was clear which way the finger goes. */
    private val waiting = ArrayList<Pt>()
    private var wentForward = false
    /** False once this drag has finished a stroke: what is left of it is no dab on the next stroke. */
    private var fresh = true
    /** True while the current stroke holds nothing but the tail of the line that finished the one before it. */
    private var tail = false

    /** How far along the stroke this drag has come, in guide points. */
    private fun moved(): Int = trails.maxOfOrNull { it.steps }.let { most -> trails.filter { it.steps >= most!! - 1 }.maxOfOrNull { it.at - it.first } } ?: 0
    /** Mostly the wrong way: a stroke that runs back over itself may have counted for a little. */
    private fun wentBack(): Boolean {
        if (!fresh || isComplete) return false
        val size = guides[strokeIndex].size
        return moved() <= -(if (wentForward) size / 3 else minOf(BACK, size - 2))
    }
    /** How much of the current stroke was covered when this drag began. */
    private var before = 0

    /** True when the last line went along the stroke the wrong way, so the screen can point the right way. */
    var wrongWay = false
        private set

    /** How many such lines there were. They count for nothing, so the recorded finger path can be dropped with them. */
    var wrongWays = 0
        private set

    private fun turned() {
        covered[strokeIndex].let { it.fill(false, minOf(before, it.size)) }
        wrongWay = true; wrongWays++; scribbled = false
    }

    /** Call when the finger goes down (or lifts) so the next drag does not join to an old point. */
    fun beginDrag() {
        // A dab too short to have a direction is taken as it is.
        val dab = waiting.toList(); waiting.clear()
        if (wentBack()) turned() else if (fresh && !wentForward && (dab.size <= DAB || moved() >= 1)) dab.forEach { touch(it.x, it.y) }
        trails = emptyList(); wentForward = false; fresh = true; missed = 0
        before = if (isComplete) 0 else covered[strokeIndex].count { it }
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
        waiting.clear()
        if (wentBack()) turned()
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
                if (step(lastX + (x - lastX) * t, lastY + (y - lastY) * t)) finished = true
            }
            travel(x, y, dist - steps * STEP)
        }
        if (step(x, y)) finished = true
        lastX = x; lastY = y
        return finished
    }

    /** Feed a single finger position, whichever way it came from. Returns true when this touch finished a stroke. */
    fun touch(x: Float, y: Float): Boolean = cover(x, y) { true }

    /** True when the next stroke is a dot, as on i and j. A dot has no direction, and a tap is enough. */
    val atDot: Boolean get() = !isComplete && (guides[strokeIndex].size - 1) * SPACING < DOT

    /** A finger that only touched ([x], [y]). It makes a dot and nothing else. Returns true when it did. */
    fun tap(x: Float, y: Float): Boolean {
        if (!atDot) return false
        beginDrag()
        if (guides[strokeIndex].minOf { hypot(it.x - x, it.y - y) } > tolerance) return false
        // The whole dot is under the finger.
        val c = guides[strokeIndex].let { it[it.size / 2] }
        return touch(c.x, c.y)
    }

    /** Where on the stroke the finger can be: the nearest guide point, one for each part of the stroke that passes by. */
    private fun follow(g: List<Pt>, x: Float, y: Float) {
        fun d(i: Int) = hypot(g[i].x - x, g[i].y - y)
        val here = g.indices.filter { d(it) <= tolerance && (it == 0 || d(it) <= d(it - 1)) && (it == g.lastIndex || d(it) < d(it + 1)) }
        if (here.isEmpty()) { missed++; return }
        val old = trails
        val reach = HOP + missed; missed = 0
        trails = here.map { i ->
            val from = old.filter { kotlin.math.abs(it.at - i) <= reach }.maxByOrNull { it.steps }
            Trail(i, from?.first ?: i, minOf(i, from?.low ?: i), (from?.steps ?: 0) + 1)
        }
    }

    /** One step of a drag. It counts once the finger has gone forward along the stroke. */
    private fun step(x: Float, y: Float): Boolean {
        if (isComplete || dead) return false
        val g = guides[strokeIndex]
        if (atDot) return touch(x, y)
        follow(g, x, y)
        waiting += Pt(x, y)
        val next = covered[strokeIndex].indexOfFirst { !it }
        // A quick finger that cuts a corner may lose the stroke for a moment. Once it is on its way it can pick it up again.
        val ahead = trails.filter { it.at - it.low >= FORWARD || (wentForward && it.at >= it.first && it.at in next..next + LOOKAHEAD) }
        if (ahead.isEmpty()) return false
        val points = waiting.toList(); waiting.clear()
        return points.any { cover(it.x, it.y) { i -> ahead.any { t -> i in t.low - BESIDE..t.at + BESIDE } } }
    }

    private fun cover(x: Float, y: Float, fits: (Int) -> Boolean): Boolean {
        if (isComplete || dead) return false
        val g = guides[strokeIndex]
        val c = covered[strokeIndex]
        var frontier = c.indexOfFirst { !it }
        if (frontier < 0) frontier = c.size
        // Only look a few points ahead of the frontier: forces the right direction.
        val limit = minOf(g.size - 1, frontier + LOOKAHEAD)
        for (i in frontier..limit) {
            if (hypot(g[i].x - x, g[i].y - y) <= tolerance && fits(i)) { if (c.none { it }) tail = !fresh else if (fresh) tail = false; c[i] = true; wentForward = true; wrongWay = false }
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
            trails = emptyList(); waiting.clear(); wentForward = false; fresh = false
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
        wrongWay = false
        forgetTravel()
        scribbled = false
        if (!isComplete && covered[strokeIndex].any { it }) { covered[strokeIndex].fill(false); if (!tail) return true }
        if (strokeIndex == 0) return false
        strokeIndex--
        covered[strokeIndex].fill(false)
        return true
    }

    /** Goes on after the first [strokes] strokes, for a page that was left or turned. */
    fun resumeAt(strokes: Int) { reset(); strokeIndex = strokes.coerceIn(0, guides.size); for (i in 0 until strokeIndex) covered[i].fill(true) }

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
        waiting.clear(); trails = emptyList()
        beginDrag()
    }

    fun reset() {
        covered.forEach { it.fill(false) }
        strokeIndex = 0
        forgetTravel()
        scribbled = false; wrongWay = false
        waiting.clear(); trails = emptyList()
    }

    private companion object {
        const val SPACING = 3f
        const val LOOKAHEAD = 8
        const val STEP = 3f
        const val DONE_FRACTION = 0.9f

        /** In guide points: so far the finger must go along a stroke before it counts as the right way, or as the wrong way. */
        const val FORWARD = 4
        const val BACK = 4
        /** How far along the stroke the finger can get in one step. */
        const val HOP = 8
        /** A drag of no more steps than this may be a dab. */
        const val DAB = 6
        const val BESIDE = 4
        /** Strokes shorter than this, such as the dot of an i, have no direction. */
        const val DOT = 12f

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
