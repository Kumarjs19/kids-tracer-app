package com.example.kidstracer.features.learning

import kotlin.random.Random

/** Something a child can name from its picture. */
data class Thing(val word: String, val emoji: String)

/**
 * Things that belong together, such as animals. The wording comes from the content file, and {it} in [fact] is the thing:
 * "The {it} is an animal." [why] is what makes them belong together.
 */
data class Group(
    val name: String, val emoji: String, val ask: String, val fact: String, val why: String,
    /** Shown in the lesson. */
    val things: List<Thing>,
    /** Kept back for "Show what you know": sorting these takes the idea, not memory. */
    val newThings: List<Thing>,
) {
    val label: String get() = if (emoji.isBlank()) name else "$emoji $name"
    fun factFor(t: Thing) = fact.replace("{it}", t.word)
}

/** A word said one clap at a time: ti, ger. The parts are for the eye; the phone's voice only ever says the whole word. */
data class Beats(val word: String, val parts: List<String>)

/** One way to sort the world: by what is alive, by what covers a body, by where food comes from. */
data class Sorting(/** Asked about one thing: "Where does the {it} live?" */ val ask: String, /** Asked about three things. */ val odd: String, val groups: List<Group>,
    /** About how words sound, so the words are said aloud with every question. Whole words only: the phone's voice cannot say one sound. */
    val listen: Boolean = false,
    /** For clapping games: every word in its beats, one for each clap. */
    val beats: Map<String, Beats> = emptyMap(),
    /** About shapes, size, weight or time, which is maths and not science. */
    val measures: Boolean = false,
) {
    val skill: Skill get() = if (listen) Skill.LISTENING else if (measures) Skill.SHAPES else Skill.SORTING
}

object SortingQuestions {
    val steps = listOf(StepKind.SORT, StepKind.ODD_ONE, StepKind.PLACE)

    /**
     * One question. The groups take turns, so the three steps of a lesson are about three different groups.
     * With [fresh] the thing asked about is one the lesson never showed.
     */
    fun ask(kind: StepKind, s: Sorting, rnd: Random, lesson: Long = 0L, fresh: Boolean = false): Question? {
        val turn = steps.indexOf(kind)
        if (turn < 0) return null
        val groups = s.groups.shuffled(Random(lesson))
        val group = groups[turn % groups.size]; val others = groups - group
        fun from(g: Group) = if (fresh) g.things + g.newThings else g.things
        val it = (if (fresh) group.newThings else group.things).random(rnd)
        return when (kind) {
            StepKind.SORT -> {
                val choices = (others.shuffled(rnd).take(2).map { g -> from(g).random(rnd) } + it).shuffled(rnd)
                pictures(kind, s, group.ask, choices, it, "Say what each picture is. Then ask yourself the question about each one.", "${group.factFor(it)} ${group.why}",
                    why = { t -> groups.single { g -> t in from(g) }.factFor(t) })
            }
            StepKind.ODD_ONE -> {
                val pair = others.random(rnd); val two = from(pair).shuffled(rnd).take(2)
                pictures(kind, s, s.odd, (two + it).shuffled(rnd), it, "Find the two that belong together first. The other one is your answer.",
                    (listOf(group.factFor(it)) + two.map(pair::factFor)).joinToString(" "))
            }
            else -> {
                val choices = groups.shuffled(rnd)
                val ask = s.ask.replace("{it}", it.word)
                Question(kind, ask, it.emoji, choices.map { g -> g.label }, choices.indexOf(group),
                    hint = "Think about each answer. Which one fits the ${it.word}?",
                    explanation = "${group.factFor(it)} ${group.why}", praise = "Yes! ${group.factFor(it)}",
                    // A child who cannot read the answers yet hears them, always in the order on the screen.
                    speak = "$ask ${choices.joinToString(", ") { g -> g.name }}?", said = choices.map { g -> g.name },
                    why = choices.map { g -> g.why }, beats = listOfNotNull(s.beats[it.word]))
            }
        }
    }

    private fun pictures(kind: StepKind, s: Sorting, prompt: String, choices: List<Thing>, right: Thing, hint: String, teach: String,
        why: (Thing) -> String = { "" }) =
        Question(kind, prompt, "", choices.map { it.emoji }, choices.indexOf(right), hint, teach, praise = "Yes! $teach", said = choices.map { it.word },
            speak = if (s.listen) "$prompt ${choices.joinToString(", ") { it.word }}." else "",
            why = choices.map(why), beats = choices.mapNotNull { s.beats[it.word] })

    fun problems(id: String, s: Sorting): List<String> = buildList {
        if (s.groups.size != 3) add("$id: needs three groups")
        val all = s.groups.flatMap { it.things + it.newThings }
        if (all.map { it.word }.toSet().size != all.size || all.map { it.emoji }.toSet().size != all.size) add("$id: one thing is in two places")
        if (all.any { it.word.isBlank() || it.emoji.isBlank() }) add("$id: every thing needs a word and a picture")
        if (s.groups.map { it.name }.toSet().size != s.groups.size) add("$id: two groups have the same name")
        if ("{it}" !in s.ask || !s.ask.endsWith("?") || !s.odd.endsWith("?")) add("$id: needs a question about one thing and one about three")
        if (s.beats.isNotEmpty()) for (g in s.groups) for (t in g.things + g.newThings) {
            val b = s.beats[t.word]
            if (b == null || b.parts.joinToString("") != t.word || b.parts.size != g.name.substringBefore(" ").toIntOrNull()) add("$id: the claps of ${t.word} do not fit")
        }
        for (g in s.groups) {
            if (g.name.isBlank() || !g.ask.endsWith("?") || "{it}" !in g.fact || !g.fact.endsWith(".") || !g.why.endsWith(".")) add("$id: ${g.name} needs a question, a fact and a reason")
            if (g.things.size < 2 || g.newThings.isEmpty()) add("$id: ${g.name} needs two things and a new one")
        }
    }
}
