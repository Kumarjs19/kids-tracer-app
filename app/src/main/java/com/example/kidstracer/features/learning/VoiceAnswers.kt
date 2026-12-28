package com.example.kidstracer.features.learning

import com.example.kidstracer.features.voice.data.NumberParser

/**
 * Turns what the speech recogniser heard into one of the options of a [Question]. Pure Kotlin, so it is tested
 * without a phone. Speech recognition is imperfect, especially for single letters, so this accepts how children
 * and recognisers actually say them ("bee", "be", "the letter b", "b for ball") and refuses to guess when the
 * heard words fit more than one option. The LLM is never involved: the answer check stays deterministic.
 */
object VoiceAnswers {

    private val letterNames: Map<Char, List<String>> = mapOf(
        'A' to listOf("a", "ay", "eh"), 'B' to listOf("b", "bee", "be"), 'C' to listOf("c", "see", "sea", "cee"),
        'D' to listOf("d", "dee"), 'E' to listOf("e", "ee"), 'F' to listOf("f", "ef", "eff"),
        'G' to listOf("g", "gee", "jee"), 'H' to listOf("h", "aitch", "age"), 'I' to listOf("i", "eye", "aye"),
        'J' to listOf("j", "jay"), 'K' to listOf("k", "kay"), 'L' to listOf("l", "el", "ell"),
        'M' to listOf("m", "em"), 'N' to listOf("n", "en"), 'O' to listOf("o", "oh", "owe"),
        'P' to listOf("p", "pee"), 'Q' to listOf("q", "queue", "cue"), 'R' to listOf("r", "are", "ar"),
        'S' to listOf("s", "ess"), 'T' to listOf("t", "tea", "tee"), 'U' to listOf("u", "you", "yu"),
        'V' to listOf("v", "vee"), 'W' to listOf("w", "double u", "double you"), 'X' to listOf("x", "ex"),
        'Y' to listOf("y", "why", "wye"), 'Z' to listOf("z", "zed", "zee"),
    )

    sealed class Result {
        /** Heard one clear answer; [index] is the option. */
        data class Picked(val index: Int, val heard: String) : Result()
        /** Nothing usable, or more than one option fits. Ask again; this is never a wrong answer. */
        object NotSure : Result()
    }

    private fun words(s: String): List<String> =
        s.lowercase().replace(Regex("[^\\p{L}\\p{N} ]"), " ").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

    /**
     * [cueWords] maps a spoken word to the option it means, e.g. "ball" to "B", so "ball" is accepted for B.
     * Alternatives are tried in the recogniser's order; the first that fits exactly one option wins.
     */
    fun match(q: Question, heard: List<String>, cueWords: Map<String, String> = emptyMap()): Result {
        for (alt in heard) {
            val hit = indicesFor(q, alt, cueWords)
            if (hit.size == 1) return Result.Picked(hit.first(), alt)
        }
        return Result.NotSure
    }

    private fun indicesFor(q: Question, alt: String, cueWords: Map<String, String>): Set<Int> {
        val found = mutableSetOf<Int>()
        val text = alt.lowercase()
        val numeric = q.options.all { it.toIntOrNull() != null }
        if (numeric) {
            // "eight", "8", "it is eight" all work; NumberParser already copes with Kannada digits and number words.
            val n = NumberParser.parse(text)
            if (n != null) q.options.forEachIndexed { i, o -> if (o.toIntOrNull() == n) found += i }
            return found
        }
        val ws = words(text)
        val joined = ws.joinToString(" ")
        q.options.forEachIndexed { i, o ->
            val names = if (o.length == 1) letterNames[o[0].uppercaseChar()].orEmpty() else listOf(o.lowercase())
            val spokenAs = names + o.lowercase()
            val viaName = spokenAs.any { n -> if (n.contains(' ')) joined.contains(n) else n in ws }
            val viaCue = cueWords.any { (w, sym) -> sym == o && w.lowercase() in ws }
            if (viaName || viaCue) found += i
        }
        return found
    }

    /** Words the app says aloud for a question. Never reads the answer out. */
    fun spoken(q: Question): String = q.speak.ifBlank { q.prompt.replace("\"", "") }

    /** What to say after the child answers. A wrong answer teaches; it never just says "wrong". */
    fun feedback(q: Question, correct: Boolean, firstTry: Boolean): String = when {
        correct && q.praise.isNotBlank() -> if (firstTry) q.praise else "That's it! " + q.praise.substringAfter("! ", q.praise)
        correct -> if (firstTry) "Well done!" else "That's it!"
        else -> "Good try! Let's look again. " + q.explanation
    }

    /** For letters: spoken word (e.g. "ball") -> symbol. Numbers have no cue words. */
    fun cueWords(items: List<LearningItem>): Map<String, String> =
        // Picture questions have the picture as the option, so a spoken word maps to that picture.
        items.filter { it.cue.isNotBlank() }.associate { it.cue.lowercase() to it.symbol } +
            items.filter { it.blend.isNotEmpty() }.associate { it.symbol.lowercase() to it.emoji }
}
