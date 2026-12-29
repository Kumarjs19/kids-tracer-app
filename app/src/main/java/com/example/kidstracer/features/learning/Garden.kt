package com.example.kidstracer.features.learning

import com.example.kidstracer.ui.art.Scenery.Prop

/**
 * Every sticker lets one thing grow in the child's garden, or an animal moves in. It only ever grows:
 * nothing withers on a day without a lesson. A full garden is kept and a new one begins.
 */
object Garden {
    /** Something in the garden. [x] and [y] are where it stands on a meadow of 100 by [HEIGHT], and [size] is how high it is. */
    data class Thing(val prop: Prop?, val animal: String?, val x: Float, val y: Float, val size: Float)

    const val HEIGHT = 84f

    /** The places from back to front. Each one always gets the same thing, so that tall ones never hide small ones. */
    private val places: List<List<Any>> = listOf(
        listOf(Prop.TREE, "🐿️", Prop.HOUSE, Prop.BUSH, Prop.TREE, Prop.BUSH),
        listOf(Prop.FLOWERS, Prop.BUSH, Prop.MUSHROOMS, "🐐", Prop.FLOWERS, Prop.TREE),
        listOf(Prop.MUSHROOMS, Prop.FLOWERS, Prop.POND, "🦆", Prop.BUSH, Prop.FLOWERS),
        listOf("🐢", Prop.FLOWERS, Prop.MUSHROOMS, Prop.FLOWERS, "🐌", Prop.MUSHROOMS),
    )
    val FULL = places.sumOf { it.size }

    /** Which garden the child is planting now, from 1. */
    fun number(stickers: Int): Int = (stickers - 1).coerceAtLeast(0) / FULL + 1

    /** The garden of today, in the order in which it grew: all over the meadow, not row by row. */
    fun of(stickers: Int): List<Thing> = List(if (stickers <= 0) 0 else (stickers - 1) % FULL + 1) { n ->
        val place = (n * 7 + 14) % FULL; val row = place / 6; val column = place % 6; val what = places[row][column]
        val size = when (what) { Prop.HOUSE, Prop.TREE -> 22f; Prop.POND -> 21f; is Prop -> 14f; else -> 10f } * (.85f + .1f * row)
        // Nothing stands in a straight line.
        Thing(what as? Prop, what as? String, 10f + 15.6f * column + (if (row % 2 == 0) 0f else 3f), 38f + 13.4f * row + listOf(0f, 2.5f, -1f, 1.5f, -.5f, 2f)[(column + row) % 6], size)
    }
}
