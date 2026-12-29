package com.example.kidstracer.features.learning

import kotlin.random.Random

/** Where something is in the picture: [x] and [y] from 0 to 1, [size] 1 is normal and 0 is not there, [turn] in degrees. */
data class Pose(val x: Float, val y: Float, val size: Float, val turn: Float)

/** One thing in the picture and where it is at each moment. Without an emoji it is drawn: a "shadow", a "puddle" or a "seesaw". */
data class Actor(val name: String, val emoji: String, val at: List<Pose>)

/** Three answers to one question. [whyNot] says, in the order of [wrong], why that answer does not hold. */
data class Choice(val ask: String, val right: String, val wrong: List<String>, val whyNot: List<String> = emptyList())

/**
 * Something to try out. The child guesses first, then watches, then says why, then uses the idea somewhere new.
 * A guess is never marked: being surprised is the point of trying.
 */
data class Experiment(
    val setup: String, /** "water", "outside" or "floor". */ val place: String,
    val actors: List<Actor>,
    /** What is said at each moment. It never says what happens, because the child is asked. */
    val moments: List<String>,
    /** What the picture shows at each moment, for a child who listens to it with a screen reader. */
    val shows: List<String>,
    val guess: Choice, val explain: Choice, /** The reason in full. */ val because: String,
    val apply: Choice, val applied: String,
    /** The same thing for real, with an adult. */
    val home: String,
)

/**
 * Three written sentences, one of them true. There is no picture and nothing is read aloud, so only reading helps.
 * With a [text], what is true can only be found by reading it: none of the three is silly.
 */
data class Truth(val right: String, val wrong: List<String>, val text: String = "")

object Experiments {
    val steps = listOf(StepKind.PREDICT, StepKind.WATCH, StepKind.EXPLAIN, StepKind.APPLY)

    fun ask(kind: StepKind, e: Experiment, rnd: Random): Question? = when (kind) {
        StepKind.PREDICT -> choice(kind, e.guess, e.guess.ask, rnd, "", "")
        StepKind.WATCH -> choice(kind, e.guess, "What did you see?", rnd, "Watch it again, and look at one thing at a time.", "${e.guess.right}.")
        StepKind.EXPLAIN -> choice(kind, e.explain, e.explain.ask, rnd, "Think of what was the same and what was different.", e.because)
        StepKind.APPLY -> choice(kind, e.apply, e.apply.ask, rnd, "Think of what you just found out. ${e.because}", e.applied)
        else -> null
    }

    /** Said after the child has seen what happened. A wrong guess is praised as much as a right one. */
    fun afterGuess(e: Experiment, guess: String): String = when (guess) {
        "" -> ""
        e.guess.right -> "It happened just as you guessed."
        else -> "That is not what you guessed. Now you know something new!"
    }

    private fun choice(kind: StepKind, c: Choice, prompt: String, rnd: Random, hint: String, teach: String): Question {
        val options = (c.wrong + c.right).shuffled(rnd)
        return Question(kind, prompt, "", options, options.indexOf(c.right), hint, teach, praise = "Yes! $teach",
            // Read out for a child who cannot read them yet, always in the order on the screen.
            speak = "$prompt ${options.joinToString(". ")}.",
            why = options.map { o -> c.wrong.indexOf(o).let { c.whyNot.getOrNull(it) } ?: "" })
    }

    fun problems(id: String, e: Experiment): List<String> = buildList {
        if (e.place !in listOf("water", "outside", "floor")) add("$id: unknown place ${e.place}")
        if (e.actors.isEmpty() || e.moments.size < 2) add("$id: needs something to watch")
        if (e.shows.size != e.moments.size || e.shows.any { it.isBlank() }) add("$id: every moment needs its picture in words")
        for (a in e.actors) {
            if (a.at.size != e.moments.size) add("$id: ${a.name} needs one place for each moment")
            if (a.at.any { it.x !in 0f..1f || it.y !in 0f..1f || it.size < 0f }) add("$id: ${a.name} leaves the picture")
            if (a.emoji.isBlank() && a.name !in listOf("shadow", "puddle", "seesaw")) add("$id: ${a.name} needs a picture")
        }
        if (e.actors.all { a -> a.at.toSet().size == 1 }) add("$id: nothing happens")
        for (c in listOf(e.guess, e.explain, e.apply)) {
            if (!c.ask.endsWith("?") || c.wrong.size != 2 || (c.wrong + c.right).toSet().size != 3) add("$id: \"${c.ask}\" needs a question and three answers")
            if (c !== e.guess && (c.whyNot.size != 2 || c.whyNot.any { !it.endsWith(".") })) add("$id: \"${c.ask}\" needs a reason for each wrong answer")
        }
        if (e.guess.ask.isBlank() || listOf(e.setup, e.because, e.applied, e.home).any { !it.endsWith(".") }) add("$id: needs a setup, reasons and something to try at home")
        if (e.moments.any { e.guess.right in it }) add("$id: tells what happens before the child is asked")
    }
}

object Truths {
    /** How many are asked in one lesson. Guessing all of them right happens once in 27 times. */
    const val ASKED = 3

    fun ask(item: LearningItem, rnd: Random): List<Question> = item.truths.shuffled(rnd).take(ASKED).map { t ->
        val options = (t.wrong + t.right).shuffled(rnd)
        val alone = t.text.isEmpty()
        Question(StepKind.TRUTH, if (alone) PROMPT else FIND_OUT, t.text, options, options.indexOf(t.right),
            hint = if (alone) "Read all the words in each sentence. Can that be?" else "Read the lines at the top again, one at a time. Who is it about?",
            explanation = if (alone) "Read each one again. Can that be?" else "Read the lines at the top once more. What do they say?", praise = "Yes! ${t.right}", canSay = false)
    }

    const val PROMPT = "Read these. Which one is true?"
    const val FIND_OUT = "Read the lines. Then find the sentence that is true."

    /** [known] is every word taught before this lesson. */
    fun problems(id: String, truths: List<Truth>, known: Set<String>): List<String> = buildList {
        if (truths.size < ASKED) add("$id: needs $ASKED sets of sentences")
        for (t in truths) {
            val all = t.wrong + t.right
            if (all.toSet().size != 3 || all.any { !it.endsWith(".") || !it.first().isUpperCase() }) add("$id: \"${t.right}\" needs three different sentences")
            if (t.text.isNotEmpty() && (t.right.dropLast(1) in t.text || !t.text.endsWith("."))) add("$id: \"${t.right}\" can be found by looking for the same words")
            (all + t.text).flatMap { it.lowercase().split(Regex("[^a-z]+")) }.filter { it.isNotEmpty() && it !in known }.forEach { add("$id: \"$it\" has not been taught") }
        }
    }
}
