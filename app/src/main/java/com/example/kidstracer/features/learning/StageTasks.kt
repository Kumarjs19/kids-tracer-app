package com.example.kidstracer.features.learning

import kotlin.random.Random

/** Things in their fixed order. */
enum class StageRow(val names: List<String>) {
    /** From the Sun outwards. */
    PLANETS(listOf("Mercury", "Venus", "Earth", "Mars", "Jupiter", "Saturn", "Uranus", "Neptune")),
    PLANT(listOf("a seed", "a root", "a green shoot", "more leaves", "a flower", "a fruit")),
}

/** The row as a picture. [hidden] is the place with a question mark, or -1 when everything is shown. */
data class Stages(val row: StageRow, val hidden: Int = -1)

object StageTasks {
    fun ask(task: ShapeGoal, rnd: Random): List<Question> {
        val row = if (task == ShapeGoal.PLANETS) StageRow.PLANETS else StageRow.PLANT; val names = row.names
        // The two ends are different questions, so at most one of them is asked.
        val places = (names.indices.drop(1).dropLast(1).shuffled(rnd).take(2) + listOf(0, names.lastIndex).random(rnd)).shuffled(rnd)
        return places.map { n ->
            val right = names[n]
            val ask = if (row == StageRow.PLANETS) when (n) { 0 -> "Which planet is nearest to the Sun?"; names.lastIndex -> "Which planet is farthest from the Sun?"; else -> "Which planet comes next after ${names[n - 1]}?" }
            else when (n) { 0 -> "What does a new plant begin with?"; names.lastIndex -> "What does the flower turn into?"; else -> "What comes next after ${names[n - 1]}?" }
            val options = (names.filter { it != right }.shuffled(rnd).take(2) + right).shuffled(rnd)
            Question(StepKind.STAGES, ask, "", options, options.indexOf(right), hint = "",
                explanation = if (row == StageRow.PLANETS) "Begin at the Sun and say the planets in order." else "Tell the story of the plant from the start.",
                praise = when {
                    n == 0 && row == StageRow.PLANETS -> "Mercury is the nearest one."
                    n == 0 -> "It all begins with a seed."
                    n == names.lastIndex && row == StageRow.PLANETS -> "Neptune is the farthest one."
                    n == names.lastIndex -> "Out of the flower comes a fruit with seeds."
                    else -> "First ${names[n - 1]}, then $right."
                },
                figure = Figure(stages = Stages(row, n), spoken = said(row) + " Number ${n + 1} is a question mark."))
        }
    }

    private fun said(row: StageRow) = if (row == StageRow.PLANETS) "The Sun and eight planets in a row." else "Six pictures of how a plant grows."

    fun example(task: ShapeGoal): Figure = (if (task == ShapeGoal.PLANETS) StageRow.PLANETS else StageRow.PLANT).let { Figure(stages = Stages(it), spoken = said(it) + " " + it.names.joinToString(", ") + ".") }
}
