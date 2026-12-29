package com.example.kidstracer.features.learning

import kotlin.math.ceil
import kotlin.math.hypot

/** A spot in the writing space. Both numbers go from 0 to 1. */
data class Spot(val x: Float, val y: Float)

/**
 * Tells whether a child wrote over a letter. The app has no checked stroke order for Kannada, so this only asks
 * that the finger went over nearly the whole letter and mostly stayed on it. It is generous, because small hands wobble.
 * [letter] holds [size] rows of [size] cells, true where the grey letter is.
 */
class WriteOver(private val size: Int, private val letter: BooleanArray) {
    init { require(letter.size == size * size) }

    fun done(strokes: List<List<Spot>>): Boolean {
        val ink = strokes.flatMap(::walk)
        val cells = letter.indices.filter { letter[it] }
        if (ink.isEmpty() || cells.isEmpty()) return false
        val inked = BooleanArray(letter.size)
        ink.forEach { (x, y) -> if (x in 0 until size && y in 0 until size) inked[y * size + x] = true }
        return cells.count { near(inked, it % size, it / size) } >= COVERED * cells.size &&
            ink.count { (x, y) -> near(letter, x, y) } >= ON_LETTER * ink.size
    }

    /** The cells under a line. A fast finger reports few points, so the way between them is filled in. */
    private fun walk(line: List<Spot>): List<Pair<Int, Int>> {
        val from = line.firstOrNull() ?: return emptyList()
        return listOf(cell(from.x, from.y)) + line.zipWithNext().flatMap { (a, b) ->
            val steps = ceil(hypot(b.x - a.x, b.y - a.y) * size).toInt().coerceAtLeast(1)
            (1..steps).map { cell(a.x + (b.x - a.x) * it / steps, a.y + (b.y - a.y) * it / steps) }
        }
    }

    private fun cell(x: Float, y: Float) = kotlin.math.floor(x * size).toInt() to kotlin.math.floor(y * size).toInt()

    private fun near(cells: BooleanArray, x: Int, y: Int): Boolean {
        for (dy in -REACH..REACH) for (dx in -REACH..REACH) {
            val cx = x + dx; val cy = y + dy
            if (cx in 0 until size && cy in 0 until size && dx * dx + dy * dy <= REACH * REACH && cells[cy * size + cx]) return true
        }
        return false
    }

    companion object {
        const val SIZE = 48
        /** How many cells the finger may be away. The lines of a letter are about two cells wide. */
        private const val REACH = 2
        private const val COVERED = 0.75f
        private const val ON_LETTER = 0.6f
    }
}
