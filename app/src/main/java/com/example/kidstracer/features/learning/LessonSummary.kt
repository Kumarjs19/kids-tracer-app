package com.example.kidstracer.features.learning

/** How far a child has got in one journey. */
data class JourneyProgress(val title: String, val emoji: String, val met: Int, val mastered: Int, val total: Int, val traced: Int)

/** One skill across everything a child has practised. [known] counts things at Mastered or better. */
data class SkillProgress(val skill: Skill, val known: Int, val practised: Int, val correct: Int, val attempts: Int, val helped: Int = 0) {
    /** "6 alone, 2 with a hint, 1 not yet": how each question was answered the first time. */
    val how: String get() = listOf(correct - helped to "alone", helped to "with a hint", attempts - correct to "not yet").filter { it.first > 0 }.joinToString(", ") { "${it.first} ${it.second}" }
}

/** What the guided lessons show about a child, for the parent dashboard. */
data class LessonSummary(
    val journeys: List<JourneyProgress>,
    /** Answers right the first time, and all answers. */
    val correct: Int,
    val answered: Int,
    val hints: Int,
    /** Symbols the child has met but cannot do alone yet, most mistakes first (at most [MAX_HELP]). */
    val needsHelp: List<String>,
    /** How many things are ready to be revised now. */
    val dueNow: Int,
    val skills: List<SkillProgress> = emptyList(),
    /** Patterns in the wrong answers that came up often enough, most common first. */
    val slips: List<Pair<Slip, Int>> = emptyList(),
) {
    val started: Boolean get() = journeys.any { it.met > 0 }
    val percent: Int get() = if (answered == 0) 0 else 100 * correct / answered

    companion object {
        const val MAX_HELP = 8

        fun of(content: Content, records: Map<String, ItemRecord>, now: Long): LessonSummary {
            val items = content.journeys.flatMap { it.items }.associateBy { it.id }
            val known = records.values.filter { it.itemId in items }
            return LessonSummary(
                journeys = content.journeys.map { j ->
                    val seen = j.items.mapNotNull { records[it.id] }
                    JourneyProgress(j.title, j.emoji, seen.size, seen.count { it.level >= Mastery.MASTERED }, j.items.size, seen.count { it.traced })
                },
                correct = known.sumOf { it.correct },
                answered = known.sumOf { it.attempts },
                hints = known.sumOf { it.hintsUsed },
                needsHelp = known.filter { it.level < Mastery.MASTERED && (it.correct < it.attempts || it.hintsUsed > 0) }
                    .sortedByDescending { it.attempts - it.correct + it.hintsUsed }
                    .map { items.getValue(it.itemId).name }.distinct().take(MAX_HELP),
                dueNow = known.count { it.dueMs in 1..now },
                skills = Skill.values().mapNotNull { s ->
                    val r = known.mapNotNull { it.skills[s] }
                    if (r.isEmpty()) null else SkillProgress(s, r.count { it.level >= Mastery.MASTERED }, r.size, r.sumOf { it.correct }, r.sumOf { it.attempts }, r.sumOf { it.helped })
                },
                slips = Slip.values().map { s -> s to known.sumOf { it.mistakes[s.name] ?: 0 } }.filter { it.second >= Slip.ENOUGH }.sortedByDescending { it.second }.take(3),
            )
        }
    }
}
