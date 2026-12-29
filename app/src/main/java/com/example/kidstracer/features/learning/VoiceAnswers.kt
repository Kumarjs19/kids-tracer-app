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
        /** Nearly an answer: "boll" when one of them is ball. The child is asked whether that was it. */
        data class Maybe(val index: Int, val heard: String) : Result()
        /** Nothing usable, or more than one option fits. Ask again; this is never a wrong answer. */
        object NotSure : Result()
    }

    /** Words that a child may leave out: "sea" is as good as "in the sea". */
    private val small = setOf("a", "an", "the", "in", "on", "from", "made")

    private fun core(answer: List<String>) = answer.filterNot { it in small }.ifEmpty { answer }

    /** The words of [answer] side by side in what was heard. "Two legs" is heard for "2 legs", and the word "ten" stays a word. */
    private fun heardAll(heard: List<String>, answer: List<String>): Boolean {
        fun counted(l: List<String>) = l.map { w -> NumberParser.parse(w)?.toString() ?: w }
        val said = core(heard)
        return said.windowed(answer.size).any { it == answer } || counted(said).windowed(answer.size).any { it == answer || answer.any { w -> w[0].isDigit() } && it == counted(answer) }
    }

    internal fun words(s: String): List<String> =
        clock(s.lowercase()).replace(Regex("['’]"), " ").replace(Regex("[^\\p{L}\\p{N} ]"), " ").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

    /** A phone writes "half past three" as 3:30. */
    private fun clock(s: String) = Regex("\\b(\\d{1,2}):(00|15|30|45)\\b").replace(s) { m ->
        val h = m.groupValues[1].toInt()
        when (m.groupValues[2]) { "00" -> "$h o clock"; "15" -> "quarter past $h"; "30" -> "half past $h"; else -> "quarter to ${h % 12 + 1}" }
    }

    /** Words that sound the same. A phone cannot know which one the child meant, so they count as one word. */
    private val sameSound: Map<String, String> = listOf(
        "two to too", "four for fore", "one won", "eight ate", "three tree free", "son sun", "see sea", "be bee", "by buy bye", "no nope nah",
        "yes yeah yep yup yah", "here hear", "there their", "hair hare", "bear bare", "tail tale", "flower flour", "red read", "blue blew", "night knight",
        "wood would", "new knew", "meat meet", "week weak", "ant aunt", "in inn", "our hour", "right write", "sail sale", "mail male", "eye i", "cent sent",
        "rain reign", "road rode", "pear pair", "plane plain", "nose knows", "feet feat", "hole whole", "cheque check", "gray grey",
    ).flatMap { g -> g.split(" ").let { l -> l.map { it to l[0] } } }.toMap()

    /** One word for all that sound like it, and for one thing and many: "cats" is as good as "cat". */
    internal fun plain(w: String): String = (if (w.length > 3 && w.endsWith("s") && !w.endsWith("ss")) w.dropLast(1) else w).let { one -> sameSound[w] ?: sameSound[one] ?: one }

    /** What a child would say for each answer, in the same order. */
    fun sayable(q: Question): List<String> = q.said.ifEmpty { q.options }

    /**
     * For picture options the child says the word ([Question.said]). For letters only the letter itself counts:
     * saying "ball" when asked for its first letter shows the child knows the picture, not the letter.
     * Alternatives are tried in the recogniser's order; the first that fits exactly one option wins. The very words count
     * before words that sound the same, and words that are only close are never an answer by themselves.
     */
    fun match(q: Question, heard: List<String>): Result {
        for (same in listOf(false, true)) for (alt in heard) indicesFor(q, alt, same).singleOrNull()?.let { return Result.Picked(it, alt) }
        for (alt in heard) near(q, alt)?.let { return Result.Maybe(it, alt) }
        return Result.NotSure
    }

    private fun indicesFor(q: Question, alt: String, sameSound: Boolean): Set<Int> {
        val found = mutableSetOf<Int>()
        val ws = words(alt)
        if (q.options.all { it.toIntOrNull() != null }) {
            // "eight", "8", "it is eight" all work; NumberParser already copes with Kannada digits and number words.
            if (unclearNumber(alt)) return found
            val n = NumberParser.parse(if (sameSound) ws.joinToString(" ") { plain(it) } else numberIn(alt))
            if (n != null) q.options.forEachIndexed { i, o -> if (o.toIntOrNull() == n) found += i }
            return found
        }
        val letters = q.said.isEmpty() && q.options.any { it.length == 1 }
        if (!letters) {
            fun form(l: List<String>) = if (sameSound) l.map(::plain) else l
            // "palm tree" is not also "tree", so the longest answer that was heard counts.
            val fits = sayable(q).map { w -> form(core(words(w))) }.map { a -> a.takeIf { heardAll(form(ws), a) } }
            fits.forEachIndexed { i, a -> if (a != null && fits.none { b -> b != null && b.size > a.size && b.containsAll(a) }) found += i }
            // "It is not an animal" does not pick the animal.
            return if ("not" in ws) found.filter { "not" in words(sayable(q)[it]) }.toSet() else found
        }
        fun named(ws: List<String>): Set<Int> {
            val joined = ws.joinToString(" ")
            return q.options.indices.filter { i ->
                val o = q.options[i]
                val names = (if (o.length == 1) letterNames[o[0].uppercaseChar()].orEmpty() else emptyList()) + o.lowercase()
                names.any { n -> if (n.contains(' ')) joined.contains(n) else n in ws }
            }.toSet()
        }
        // A phone may write a long "b" as "bb".
        val said = ws.map { w -> if (w.length > 1 && w.toSet().size == 1 && w != "ee") w.take(1) else w }
        // In "it's a b" and "i think b" the first words are not the letters A and I.
        return named(said).let { if (it.size > 1) named(said.dropWhile { w -> w in opening && w != said.last() }) else it }
    }

    /** "Not eight", "five or eight" and "one two three" name no one number, so the child is asked again. "Twenty one" and "eight eight" do. */
    private fun unclearNumber(alt: String): Boolean {
        val ws = alt.lowercase().split(Regex("[\\s,.!?\\-]+")).filter { it.isNotEmpty() }
        if (ws.any { it in noOneNumber }) return true
        val said = ws.filter { it !in ALSO_NUMBERS }.mapNotNull { NumberParser.parse(it) }.distinct()
        return said.size > 1 && NumberParser.parse(numberIn(alt)).let { n -> n == null || n < 21 || said.any { it > n } }
    }

    /** "To" and "for" are only numbers when no real number was said: "I want to say five". */
    private fun numberIn(alt: String): String = alt.lowercase().split(Regex("[\\s,.!?\\-]+")).filter { it !in ALSO_NUMBERS }.joinToString(" ").takeIf { NumberParser.parse(it) != null } ?: alt.lowercase()

    private val ALSO_NUMBERS = setOf("to", "too", "for", "ate")
    private val noOneNumber = setOf("not", "isn't", "isn’t", "or", "ಅಲ್ಲ", "ಅಥವಾ")

    private val opening = setOf("it", "s", "is", "this", "that", "the", "letter", "i", "think", "say", "a", "an")

    /** Words that phones write for a letter's name said alone. They are ordinary words too, so the child is asked. */
    private val likeLetter = mapOf("hey" to 'A', "he" to 'E', "off" to 'F', "if" to 'F', "hi" to 'I', "all" to 'L', "am" to 'M', "and" to 'N', "in" to 'N', "yes" to 'S', "we" to 'V')

    /** The one answer that differs from a heard word by a letter or two. Letters and very short words are left alone: they are all alike. */
    private fun near(q: Question, alt: String): Int? {
        val ws = words(alt).filter { it.length >= 3 }
        if ("not" in ws) return null
        if (q.said.isEmpty()) words(alt).singleOrNull()?.let { likeLetter[it] }?.let { l -> q.options.indexOfFirst { it.equals(l.toString(), ignoreCase = true) }.takeIf { it >= 0 }?.let { return it } }
        val far = sayable(q).map { o ->
            val name = words(o.toIntOrNull()?.let { NUMBERS.getOrNull(it) } ?: o).singleOrNull()?.takeIf { it.length >= 3 }
            if (name == null) 99 else ws.minOfOrNull { w -> apart(w, name).let { d -> if (d <= if (name.length >= 6) 2 else 1) d else 99 } } ?: 99
        }
        val best = far.minOrNull() ?: return null
        return far.indices.singleOrNull { far[it] == best }?.takeIf { best < 99 }
    }

    private val NUMBERS = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve",
        "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen", "twenty")

    /** How many letters have to be changed, added or left out to turn one word into the other. */
    internal fun apart(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val next = IntArray(b.length + 1); next[0] = i
            for (j in 1..b.length) next[j] = minOf(row[j] + 1, next[j - 1] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            row = next
        }
        return row[b.length]
    }

    /**
     * What the child reads after speaking. It always shows the words that were heard. Without any words it says what to do about it,
     * by [error], the number that Android gives (SpeechRecognizer.ERROR_…).
     */
    fun note(r: Result, heard: List<String>, error: Int?, practice: Boolean = false): String = noteFor(r, heard, error).let {
        // On a practice page there are no answers to tap.
        if (!practice) it else it.replace(" I can't find that in the answers. Say it again, or tap your answer.", " Say it again.")
            .replace(", or tap your answer", "").replace(" Tap your answer, or ask", " Ask").replace(" Tap your answer.", " You can go on with Next.")
    }

    private fun noteFor(r: Result, heard: List<String>, error: Int?): String = when {
        r is Result.Picked -> "I heard “${r.heard}”"
        r is Result.Maybe -> "I heard “${r.heard}”. Is that what you said?"
        heard.isNotEmpty() -> "I heard “${heard.first()}”. I can't find that in the answers. Say it again, or tap your answer."
        error == 1 || error == 2 || error == 4 -> "This phone needs the internet to understand speech just now. Tap your answer."
        error == 9 -> "The microphone is switched off for this app. Tap your answer, or ask a grown-up to allow it."
        error == 12 || error == 13 -> "This phone cannot understand spoken English yet. A grown-up can add it in the phone's speech settings. Tap your answer."
        error == 6 -> "I was listening, but no voice reached me. Wait for “Speak now”, then speak close to the phone."
        error == 7 -> "Your voice reached me, but I could not make out the word. Say it once more, a little slower."
        else -> "The microphone was busy. Tap 🎤 and say it again, or tap your answer."
    }

    /** What to play for a question: real sounds when [canPlay] says all of them are recorded, else words only. */
    fun script(q: Question, canPlay: (String) -> Boolean): List<Say> =
        if (q.sounds.isNotEmpty() && q.sounds.all(canPlay)) q.script else listOf(Say.Words(spoken(q)))

    /** Words the app says aloud for a question. Never reads the answer out. */
    fun spoken(q: Question): String = q.speak.ifBlank { q.prompt.replace("\"", "") }

    /** What to say after the child answers. A wrong answer teaches; it never just says "wrong". */
    fun feedback(q: Question, correct: Boolean, firstTry: Boolean, slip: Slip? = null, picked: Int = -1): String = when {
        correct && q.praise.isNotBlank() -> if (firstTry) q.praise else "That's it! " + q.praise.substringAfter("! ", q.praise)
        correct -> if (firstTry) "Well done!" else "That's it!"
        else -> "Good try! " + (slip?.say ?: q.why.getOrNull(picked)?.ifBlank { null } ?: "Let's look again.") + " " + q.explanation
    }
}
