package com.example.kidstracer.features.learning

import kotlin.random.Random

/** One question of a [Quiz]. [text] is a sentence, with ___ where a word is missing. [because] is said after an answer and teaches the fact. */
data class QuizCard(val emoji: String, val ask: String, val text: String, val right: String, val wrong: List<String>, val because: String)

/** A small collection of facts or words: what is taught first, and more questions than one lesson asks, so that the next time is different. */
data class Quiz(
    val teach: String, val hint: String, val skill: Skill,
    /** Examples for the first page. */
    val show: List<Thing>,
    val cards: List<QuizCard>,
    /** True when the answers sound the same, so that hearing or saying them proves nothing. */
    val sameSound: Boolean = false,
)

object Quizzes {
    const val PARTS = 4
    const val BLANK = "___"

    /** "A apple" and "an dog". Words such as "hour" and "unicorn", where the letter is not the sound, are left alone. A letter with a dash or comma is a name of the letter. */
    private val ARTICLE = Regex("\\b(?:a (?!is |in |one|uni|use|eu)[aeiou][a-z]+|an (?!hour|honest)[^aeiou\\W][a-z]+)", RegexOption.IGNORE_CASE)

    /** The sentence as it is said aloud. Where the answers sound the same the word is said, because only its spelling is asked. */
    private fun said(q: Quiz, c: QuizCard): String = c.text.replace(BLANK, if (q.sameSound) c.right else "... something ...")

    fun ask(q: Quiz, rnd: Random): List<Question> = q.cards.shuffled(rnd).distinctBy { it.right }.take(PARTS).map { c ->
        val options = (c.wrong + c.right).shuffled(rnd)
        val words = options.map { o -> o.filter { it.code < 0x2000 && it != '!' }.trim() }
        // Said aloud, so that a child who does not read yet can answer too.
        val choice = if (q.sameSound) "" else words.dropLast(1).joinToString(", ") + ", or " + words.last() + "?"
        Question(
            StepKind.QUIZ, c.ask, if (c.text.isEmpty()) c.emoji else "${c.emoji}\n${c.text}", options, options.indexOf(c.right), hint = q.hint,
            explanation = c.because, praise = c.because, speak = listOf(c.ask, said(q, c), choice).filter { it.isNotEmpty() }.joinToString(" "),
            // "A" and "an" are too short to be heard well.
            canSay = !q.sameSound && words.all { it.length > 2 }, said = if (words == options) emptyList() else words,
        )
    }

    /** What is wrong with the content, in words. */
    fun problems(id: String, q: Quiz): List<String> = buildList {
        if (q.teach.isBlank() || q.hint.isBlank() || q.show.size < 3) add("$id: needs something to teach, a hint and three examples")
        if (q.cards.distinctBy { it.right }.size < minOf(PARTS, if (q.cards.all { it.wrong.size == 1 }) 2 else 3)) add("$id: too few different answers")
        if (q.cards.map { it.ask + it.emoji + it.text + it.right }.toSet().size != q.cards.size) add("$id: a question is there twice")
        for (c in q.cards) {
            if (c.wrong.isEmpty() || (c.wrong + c.right).map { it.lowercase() }.toSet().size != c.wrong.size + 1) add("$id: \"${c.ask} ${c.text}\" needs different answers")
            if (c.because.isBlank() || c.emoji.isBlank()) add("$id: \"${c.ask} ${c.text}\" needs a reason and a picture")
            for (s in listOf(c.ask, c.text, c.because)) ARTICLE.find(s)?.let { add("$id: \"${it.value}\" needs the other one of a and an") }
            if (c.text.isEmpty() && Regex("[a-z]+").findAll(c.ask.lowercase()).any { it.value == c.right.lowercase() }) add("$id: \"${c.ask}\" gives the answer away")
        }
    }
}
