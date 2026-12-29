package com.example.kidstracer.features.worksheet.engine

import kotlin.math.hypot

/** One finger, pen or part of a hand on the glass. */
data class Touch(val id: Long, val x: Float, val y: Float, val pen: Boolean = false)

/** What the touches mean. */
sealed class HandAct {
    data class Start(val x: Float, val y: Float) : HandAct()
    data class Draw(val x: Float, val y: Float) : HandAct()
    object End : HandAct()
    /** The stroke was the beginning of a pinch, so it is taken back. */
    object Cancel : HandAct()
    object Pinch : HandAct()
    object DoubleTap : HandAct()
    /** A finger that touched one place and was lifted, as for the dot of an i. A second quick one is a [DoubleTap] instead. */
    data class Tap(val x: Float, val y: Float) : HandAct()
}

/**
 * Tells writing from zooming, also when a child rests the hand on the glass.
 *
 * - One finger writes, once it has moved further than [slop].
 * - Two fingers that land together zoom and slide. They never leave a mark, until all are lifted.
 * - A hand that lies still while a finger writes, or that comes down in the middle of a stroke, is a resting hand: it is ignored until it is lifted.
 * - A finger that comes down and is lifted without moving is a tap, also while the hand rests on the glass.
 * - While a pen touches the glass, only the pen writes.
 */
class Hand(private val slop: Float) {
    private class Landed(val x: Float, val y: Float, val ms: Long, val pen: Boolean) { var moved = 0f }

    private val down = LinkedHashMap<Long, Landed>()
    private val resting = HashSet<Long>()
    private var writer: Long? = null
    private var pinching = false
    private var marked = false
    private var mostFingers = 0
    private var firstMs = 0L
    private var tapMs = Long.MIN_VALUE / 2; private var tapX = 0f; private var tapY = 0f
    private var last: Touch? = null

    val busy: Boolean get() = writer != null || pinching

    /** [now] are the touches on the glass at the moment [ms]; empty when the last one was lifted. */
    fun on(ms: Long, now: List<Touch>): List<HandAct> {
        val out = mutableListOf<HandAct>()
        if (down.isEmpty() && now.isEmpty()) return out
        if (down.isEmpty() && now.isNotEmpty()) { firstMs = ms; marked = false; mostFingers = 0 }
        val ids = now.map { it.id }.toSet()
        val tapped = tapOf(ms, ids)
        down.keys.retainAll(ids); resting.retainAll(ids)
        val new = now.filter { it.id !in down }
        now.forEach { t -> down.getOrPut(t.id) { Landed(t.x, t.y, ms, t.pen) }.let { it.moved = maxOf(it.moved, hypot(t.x - it.x, t.y - it.y)) } }
        mostFingers = maxOf(mostFingers, now.size)
        now.firstOrNull()?.let { last = it }

        val w = writer
        if (w != null) {
            val at = now.firstOrNull { it.id == w }
            when {
                at == null -> { out += HandAct.End; writer = null; resting += ids }
                new.isNotEmpty() && !at.pen && new.none { it.pen } && ms - down.getValue(w).ms < TOGETHER_MS -> { out += HandAct.Cancel; writer = null; pinching = true }
                else -> { resting += ids - w; out += HandAct.Draw(at.x, at.y) }
            }
        } else if (pinching) {
            if (now.size >= 2) out += HandAct.Pinch
        } else {
            val pens = now.filter { it.pen }
            val able = pens.ifEmpty { now.filter { it.id !in resting } }
            val newest = able.maxByOrNull { down.getValue(it.id).ms }
            if (newest != null) {
                val n = down.getValue(newest.id); val others = able.filter { it.id != newest.id }.map { down.getValue(it.id) }
                val handLies = others.all { n.ms - it.ms >= TOGETHER_MS && it.moved <= 2 * slop }
                if (handLies) {
                    if (n.moved > slop) { writer = newest.id; marked = true; resting += ids - newest.id; out += HandAct.Start(n.x, n.y); out += HandAct.Draw(newest.x, newest.y) }
                } else if (able.any { down.getValue(it.id).moved > slop / 2 }) { pinching = true; out += HandAct.Pinch }
            }
        }

        if (now.isEmpty()) {
            val t = last; var twice = false
            if (!marked && !pinching && mostFingers == 1 && t != null && ms - firstMs < TAP_MS) {
                if (ms - tapMs < TWICE_MS && hypot(t.x - tapX, t.y - tapY) < slop * 6) { tapMs = Long.MIN_VALUE / 2; twice = true; out += HandAct.DoubleTap } else { tapMs = ms; tapX = t.x; tapY = t.y }
            }
            if (tapped != null && !twice) out += tapped
            pinching = false; resting.clear(); down.clear()
        } else if (tapped != null) out += tapped
        return out
    }

    /** The tap that ends now that only [left] are on the glass, if there is one. */
    private fun tapOf(ms: Long, left: Set<Long>): HandAct.Tap? {
        if (writer != null || pinching) return null
        val (id, t) = down.entries.filter { it.key !in left && it.key !in resting }.maxByOrNull { it.value.ms } ?: return null
        val others = down.filterKeys { it != id }.values
        val penElsewhere = !t.pen && others.any { it.pen }
        if (penElsewhere || t.moved > slop || ms - t.ms >= PRESS_MS || !t.pen && others.any { t.ms - it.ms < TOGETHER_MS }) return null
        return HandAct.Tap(t.x, t.y)
    }

    companion object {
        /** Fingers that land within this time belong to one pinch. */
        const val TOGETHER_MS = 200L
        /** A small child presses a dot slowly. Longer than this is a hand that lies there. */
        private const val PRESS_MS = 900L
        private const val TAP_MS = 300L
        private const val TWICE_MS = 350L
    }
}
