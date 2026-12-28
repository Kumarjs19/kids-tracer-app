package com.example.kidstracer.features.learning

import kotlin.math.abs

/** What a wrong answer looks like. A pattern in a child's answers, never a judgement about the child. */
enum class Slip(/** For the parent. */ val label: String, /** Something to do together. */ val tip: String, /** Said to the child before the explanation. */ val say: String) {
    LOOK_ALIKE("Mixes up letters or numbers that look alike", "Trace the two next to each other and say what is different.", "Those two look alike."),
    FIRST_LETTER("Checks the first letter but misses the rest of the word", "Cover the word. Uncover one letter at a time, right to the end.", "The first letter is right. Look at the rest of the word too."),
    PART_SENTENCE("Reads only part of the sentence", "Put a finger under each word, up to the full stop.", "You found some of the sentence. Let's read all the words."),
    ONE_OFF("One too many or one too few", "Move or touch each thing while counting it.", "So close! Just one away."),
    OTHER_SIGN("Adds instead of taking away, or the other way round", "Tell the sum as a story first: do things come, or do they go?", "Think: do we put together, or take away?"),
    COPIED("Picks a number that is in the question", "Ask what the question wants to know before looking at the answers.", "That number is part of the question. What do we need to find?"),
    LOST_NOT("Misses the little word \"not\"", "Read a sentence with and without \"not\", and ask what changes.", "Look for the little word not."),
    WORD_ORDER("Knows the words but mixes up who does what", "Ask after each sentence: who does it?", "The words are the same, but look at which one comes first."),
    ONE_WORD("Takes one word for another", "Find the word that is different in two sentences, and read it letter by letter.", "Nearly! One word is different. Look at every letter.");

    companion object {
        /** Seen this often before a parent is told: once can be a slip of the finger. */
        const val ENOUGH = 2

        /** What picking the sentence [picked] instead of [right] looks like. */
        fun ofSentence(right: String, picked: String): Slip? {
            fun words(s: String) = s.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
            val r = words(right); val p = words(picked)
            return when {
                r == p -> null
                r - "not" == p - "not" -> LOST_NOT
                r.sorted() == p.sorted() -> WORD_ORDER
                r.size == p.size && r.indices.count { r[it] != p[it] } == 1 -> ONE_WORD
                else -> null
            }
        }

        /** What picking option [picked] looks like, or null when nothing fits or more than one thing does. No guessing. */
        fun of(kind: StepKind, item: LearningItem, q: Question, picked: Int, lesson: Long): Slip? {
            val answer = q.options.getOrNull(q.answerIndex) ?: return null
            val got = q.options.getOrNull(picked)?.takeIf { it != answer } ?: return null
            val fits = mutableSetOf<Slip>()
            if (kind == StepKind.FIND || kind == StepKind.SOUND || kind == StepKind.COUNT) if (got in item.confusableWith) fits += LOOK_ALIKE
            if (item.blend.isNotEmpty()) {
                val word = q.said.getOrNull(picked) ?: got
                if (word.take(1) == item.symbol.take(1)) fits += FIRST_LETTER
            }
            if (kind == StepKind.SENTENCE && got.split(" ").intersect(answer.split(" ").toSet()).isNotEmpty()) fits += PART_SENTENCE
            val n = got.toIntOrNull(); val right = answer.toIntOrNull()
            // The biggest or smallest of three is not counted, and neither is odd or even.
            if (n != null && right != null && kind != StepKind.COMPARE) {
                if (abs(n - right) == 1) fits += ONE_OFF
                item.sums?.let { rule ->
                    val f = QuestionFactory.factFor(kind, rule, lesson)
                    val other = if (f.kind == SumKind.TAKE_AWAY) f.a + f.b else abs(f.a - f.b)
                    if (kind != StepKind.MISSING && f.kind != SumKind.PARTS && n == other) fits += OTHER_SIGN
                    val shown = if (kind == StepKind.MISSING) listOf(if (f.kind == SumKind.PARTS) f.b else f.a, if (f.kind == SumKind.PARTS) f.a else f.answer) else listOf(f.a, f.b)
                    if (n in shown) fits += COPIED
                }
            }
            return fits.singleOrNull()
        }
    }
}
