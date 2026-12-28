package com.example.kidstracer.features.learning

/** Finds the words of a line, so each one can light up as it is spoken and can be tapped to hear it. */
object ReadAlong {
    /** Where each word is in [line], without the full stop after it. */
    fun words(line: String): List<IntRange> = Regex("[\\p{L}\\p{N}']+").findAll(line).map { it.range }.toList()

    /** The word at a letter's place, or -1 in a gap. */
    fun at(line: String, index: Int): Int = words(line).indexOfFirst { index in it }

    /** The word a voice has just begun. Some voices count the space or a quote mark before it, so the next word is taken then. */
    fun spoken(line: String, start: Int): Int = words(line).indexOfFirst { start <= it.last }

    /** The word itself, as the lessons write it. */
    fun word(line: String, n: Int): String = words(line).getOrNull(n)?.let { line.substring(it).lowercase() } ?: ""

    /** Sounds first and then the word, when every sound can be heard. Otherwise only the word. */
    fun script(word: String, sounds: List<String>?, canPlay: (List<String>) -> Boolean): List<Say> =
        if (!sounds.isNullOrEmpty() && canPlay(sounds)) sounds.map { Say.Sound(it) } + Say.Words(word) else listOf(Say.Words(word))
}
