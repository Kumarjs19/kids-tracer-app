package com.example.kidstracer.features.learning

import kotlin.random.Random

/** One change in a chain of words: put [answer] at [place] of [from] and it says [to]. [tiles] are the letters to choose from. */
data class WordChange(val from: LearningItem, val to: LearningItem, val place: Int, val tiles: List<Char>) {
    val answer: Char get() = to.symbol[place]
    /** For the hint. Which part of the word to listen to. */
    val part: String get() = WordChain.part(to.symbol, place)
}

/** Words that differ in one letter each time: cat, hat, bat, bag. Hearing which sound changed is harder than sounding out one word. */
object WordChain {
    /** Letters with the same sound are never offered together, since a child going by ear could rightly pick either. */
    private val alike = listOf(setOf('c', 'k', 'q'), setOf('g', 'j'), setOf('c', 's'), setOf('x', 'z'))

    /** Where two words differ, or null unless it is in exactly one letter. */
    fun place(a: String, b: String): Int? = if (a.length != b.length) null else a.indices.filter { a[it] != b[it] }.singleOrNull()

    /** A vowel is only offered against vowels, and a consonant against consonants, so the answer cannot be guessed from the shape of the word. */
    fun changes(words: List<LearningItem>, letters: Set<Char>, rnd: Random): List<WordChange> = words.zipWithNext { a, b ->
        val at = requireNotNull(place(a.symbol, b.symbol)) { "${a.symbol} and ${b.symbol} differ in more than one letter" }
        val right = b.symbol[at]
        WordChange(a, b, at, tiles(right, letters - a.symbol[at], rnd))
    }

    /** [right] and two letters that cannot be right too. */
    fun tiles(right: Char, letters: Set<Char>, rnd: Random): List<Char> {
        val wrong = letters.filter { c -> c != right && (c in VOWELS) == (right in VOWELS) && alike.none { c in it && right in it } }
        // Nor two wrong ones with the same sound: that would show that neither can be right.
        val fair = wrong.shuffled(rnd).fold(emptyList<Char>()) { l, c -> if (alike.any { s -> c in s && l.any { it in s } }) l else l + c }
        return (fair.take(2) + right).shuffled(rnd)
    }

    /** Which part of a word to listen to. */
    fun part(word: String, place: Int): String = when (place) { 0 -> "start"; word.lastIndex -> "end"; else -> "middle" }

    const val VOWELS = "aeiou"
}
