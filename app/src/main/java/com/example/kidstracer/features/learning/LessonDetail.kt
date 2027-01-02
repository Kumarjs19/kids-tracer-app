package com.example.kidstracer.features.learning

import kotlin.random.Random

/** One finished lesson, question by question, so a parent can see what a percentage hides. */
data class LessonDetail(val title: String, val atMs: Long, val lines: List<String>) {
    companion object {
        const val SHOWN = 3

        /** The newest finished lessons first. [attempts] holds only the last few, so this is never a full history. */
        fun of(content: Content, attempts: List<LessonAttempt>): List<LessonDetail> {
            val items = content.journeys.flatMap { it.items }.associateBy { it.id }
            return attempts.filter { it.done && it.answers.isNotEmpty() && it.itemId in items }.sortedByDescending { it.updatedMs }.take(SHOWN).map { a ->
                val item = items.getValue(a.itemId)
                LessonDetail(item.name, a.updatedMs, a.answers.map { x ->
                    val how = if (!x.correct) "not yet" + (x.slip?.let { ". ${it.label}" } ?: "") else if (a.helped(x)) "right, with help" else "right alone"
                    "${asked(item, a, x)}: $how"
                })
            }
        }

        private fun asked(item: LearningItem, a: LessonAttempt, x: StepAnswer): String = when (x.kind) {
            StepKind.TEAM -> LetterTeams.hear(item.teams, a.seed, Random(a.seed * 31 + x.kind.ordinal)).getOrNull(x.part)?.let { "Letters missing in ${it.stimulus.substringAfter("\n")}" }
            StepKind.TEAM_READ -> LetterTeams.toRead(item.teams, a.seed).getOrNull(x.part)?.let { "Read ${it.symbol}" }
            StepKind.CLOCK -> item.hands?.let { HandsOnTasks.readClock(it.clock, Random(a.seed * 31 + x.kind.ordinal)).getOrNull(x.part) }?.let { "Read ${it.options[it.answerIndex]}" }
            StepKind.SET_CLOCK -> item.hands?.let { HandsOnTasks.setClock(it.clock, Random(a.seed * 31 + x.kind.ordinal)).getOrNull(x.part) }?.let { "Move the hands to ${it.label}" }
            StepKind.LATER -> item.hands?.let { HandsOnTasks.later(it.clock, Random(a.seed * 31 + x.kind.ordinal)).getOrNull(x.part) }?.prompt?.trimEnd('?')
            StepKind.GEOMETRY, StepKind.ALGEBRA, StepKind.TENS_ONES, StepKind.GROUPS, StepKind.CALENDAR, StepKind.WHERE, StepKind.SIGNS, StepKind.PARTS, StepKind.STAGES -> item.hands?.shapes?.let { ShapeTasks.ask(it, Random(a.seed * 31 + x.kind.ordinal)).getOrNull(x.part) }?.let { q -> q.stimulus.replace("\n", ", ").ifEmpty { q.prompt.trimEnd('?') + (q.figure?.let { " (${it.spoken.replaceFirstChar { c -> c.lowercase() }})" } ?: "") } }
            StepKind.QUIZ -> item.quiz?.let { Quizzes.ask(it, Random(a.seed * 31 + x.kind.ordinal)).getOrNull(x.part) }?.let { "${it.prompt.trimEnd('?')} ${it.stimulus.replace("\n", " ")}: ${it.options[it.answerIndex]}" }
            StepKind.PAY -> item.hands?.let { HandsOnTasks.pay(it, Random(a.seed * 31 + x.kind.ordinal)).getOrNull(x.part) }?.let { if (it.given > 0) "Give change for ${it.rupees} out of ${it.given} rupees" else if (it.fewest) "Pay ${it.rupees} rupees with the fewest coins" else "Pay ${it.rupees} rupees" }
            StepKind.DECODE -> item.fresh.getOrNull(x.part)?.symbol
            // The same questions as the child had, because they are made from the lesson's own number.
            StepKind.TRUTH -> Truths.ask(item, Random(a.seed * 31 + x.kind.ordinal)).getOrNull(x.part)?.let { "\"${it.options[it.answerIndex].removeSuffix(".")}\"" }
            StepKind.LAY -> item.hands?.blocks?.let { HandsOnTasks.lengths(it, Random(a.seed * 31 + x.kind.ordinal)).getOrNull(x.part) }?.let { "Measure a line of $it blocks" }
            StepKind.ORDER -> item.hands?.let { HandsOnTasks.orders(it, Random(a.seed * 31 + x.kind.ordinal)).getOrNull(x.part) }?.ask?.trimEnd('.', '?')
            StepKind.TURNED -> HandsOnTasks.shapes(Random(a.seed * 31 + x.kind.ordinal)).getOrNull(x.part)?.let { "Find all the ${it.target.plural}" }
            else -> null
        } ?: x.kind.label
    }
}
