package com.example.kidstracer.features.learning

/**
 * A word being made from letter tiles. Pure and immutable, so each tap gives a new state and it can be tested.
 * [slots] holds the tile index in each place, or null. Tiles are tracked by index because a word can repeat a letter.
 */
data class WordBuild(
    val word: String,
    val tiles: List<Char>,
    val slots: List<Int?> = List(word.length) { null },
    /** How many times a full but wrong word was made. */
    val misses: Int = 0,
) {
    val full: Boolean get() = slots.none { it == null }
    val solved: Boolean get() = full && slots.indices.all { rightAt(it) }

    fun letterAt(slot: Int): Char? = slots[slot]?.let { tiles[it] }
    fun used(tile: Int): Boolean = tile in slots
    private fun rightAt(slot: Int) = letterAt(slot) == word[slot]

    /** Puts a tile in the first empty place. */
    fun place(tile: Int): WordBuild {
        val free = slots.indexOf(null)
        if (free < 0 || used(tile) || tile !in tiles.indices) return this
        return copy(slots = slots.toMutableList().also { it[free] = tile })
    }

    /** Takes the tile in a place back. A finished word stays finished. */
    fun lift(slot: Int): WordBuild =
        if (solved || slots[slot] == null) this else copy(slots = slots.toMutableList().also { it[slot] = null })

    /** After a full but wrong word: right letters stay where they are, the others go back to the tray. */
    fun settle(): WordBuild =
        if (!full || solved) this else copy(slots = slots.mapIndexed { i, t -> if (rightAt(i)) t else null }, misses = misses + 1)
}
