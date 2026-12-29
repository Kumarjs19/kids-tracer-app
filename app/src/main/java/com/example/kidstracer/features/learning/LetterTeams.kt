package com.example.kidstracer.features.learning

import kotlin.random.Random

/** A word with a team in it, cut where the sounds change: sh, i, p. [canRead] is false when the rest is not taught yet, as in thumb. */
data class TeamWord(val parts: List<String>, val emoji: String, val canRead: Boolean) {
    val word: String get() = parts.joinToString("")
}

/** Two letters that make one sound. The first word shows it, the others are asked about. The voice only ever says whole words. */
data class LetterTeam(val letters: String, val words: List<TeamWord>) {
    val example: TeamWord get() = words.first()
}

object LetterTeams {
    val steps = listOf(StepKind.TEAM, StepKind.TEAM_READ)

    /** A word to read for each team that has one, and another one to hear. [lesson] keeps them apart: no word is said first and read later. */
    private fun words(teams: List<LetterTeam>, lesson: Long): Pair<List<Pair<LetterTeam, TeamWord>>, List<TeamWord>> {
        val rnd = Random(lesson); val heard = mutableListOf<Pair<LetterTeam, TeamWord>>(); val read = mutableListOf<TeamWord>()
        for (t in teams) {
            val rest = t.words.drop(1).shuffled(rnd)
            val r = rest.firstOrNull { it.canRead }?.also { read += it }
            heard += t to rest.first { it != r }
        }
        return heard to read
    }

    /** One question for each team: the word is said and shown as a picture, and its team is missing. */
    fun hear(teams: List<LetterTeam>, lesson: Long, rnd: Random): List<Question> = words(teams, lesson).first.shuffled(rnd).map { (t, w) ->
        val options = teams.map { it.letters }.shuffled(rnd)
        val cut = w.parts.joinToString(" · ")
        Question(StepKind.TEAM, "Which letters are missing?", "${w.emoji}\n${w.parts.joinToString("") { if (it == t.letters) "__" else it }}", options, options.indexOf(t.letters),
            hint = "Say the word slowly. Then compare: " + teams.joinToString(", ") { "${it.letters} is in ${it.example.word}" } + ".",
            explanation = "It is ${w.word}: $cut.", praise = "$cut makes ${w.word}.", speak = "${w.word}. Which letters are missing from ${w.word}?", canSay = false)
    }

    /** The words to read alone, never said before. */
    fun toRead(teams: List<LetterTeam>, lesson: Long): List<LearningItem> = words(teams, lesson).second.map(::asItem)

    fun read(teams: List<LetterTeam>, lesson: Long, rnd: Random): List<Question> {
        val all = teams.flatMap { it.words }.filter { it.canRead }
        return toRead(teams, lesson).map { w ->
            val pictures = (all.filter { it.word != w.symbol }.shuffled(rnd).take(2).map { it.emoji } + w.emoji).shuffled(rnd)
            Question(StepKind.TEAM_READ, "Read this new word. Which picture is it?", w.symbol, pictures, pictures.indexOf(w.emoji),
                hint = "Two letters in one box make one sound. Say each box, then push the sounds together.",
                explanation = "It says ${w.symbol}.", said = pictures.map { p -> all.single { it.emoji == p }.word })
        }
    }

    /** The picture of every word in the lessons about teams. */
    fun pictures(content: Content): Map<String, String> = content.journeys.flatMap { it.items }.flatMap { it.teams }.flatMap { it.words }.associate { it.word to it.emoji }

    private fun asItem(w: TeamWord) = LearningItem("team:${w.word}", w.word, "", w.emoji, emptyList(), 0, parts = w.parts)

    fun problems(id: String, teams: List<LetterTeam>, letters: Set<String>): List<String> = buildList {
        if (teams.size != 3 || teams.map { it.letters }.toSet().size != 3) add("$id: needs three teams")
        val all = teams.flatMap { it.words }
        if (all.map { it.word }.toSet().size != all.size || all.map { it.emoji }.toSet().size != all.size) add("$id: a word or picture is used twice")
        if (all.count { it.canRead } < 4 || teams.count { t -> t.words.drop(1).any { it.canRead } } < 2) add("$id: needs more words to read")
        for (t in teams) {
            if (t.letters.length != 2 || t.words.size < 3) add("$id: ${t.letters} needs two letters and three words")
            for (w in t.words) {
                if (w.parts.count { it == t.letters } != 1) add("$id: ${w.word} needs ${t.letters} once")
                if (teams.any { it != t && it.letters in w.word }) add("$id: ${w.word} has two of the teams")
                if (w.canRead) w.parts.filter { it != t.letters && it !in letters && it !in KNOWN }.forEach { add("$id: \"$it\" in ${w.word} has not been taught") }
            }
        }
    }

    /** Teams that an earlier set has taught. */
    private val KNOWN = setOf("sh", "ch", "th")
}
