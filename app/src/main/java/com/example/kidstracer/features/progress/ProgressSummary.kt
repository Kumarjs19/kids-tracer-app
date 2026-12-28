package com.example.kidstracer.features.progress

import com.example.kidstracer.features.worksheet.data.CursiveGlyphs

data class Score(val correct: Int, val total: Int) {
    val percent: Int get() = if (total == 0) 0 else (100f * correct / total).toInt()
}

data class StudentSummary(
    val totalSessions: Int,
    val lastActiveMs: Long?,
    /** Letters/words traced and how many rounds, most practised first. */
    val traced: List<Pair<String, Int>>,
    /** Quiz accuracy per operation key (ADD, SUB, MUL, DIV). */
    val quizByOp: Map<String, Score>,
    val quizOverall: Score,
    val abacus: Score,
    /** Practice sessions per day for the last 7 days, oldest first; label is "-6".."0" days ago. */
    val last7Days: List<Int>,
    val streakDays: Int,
    /** Operations with at least [MIN_FOR_ADVICE] questions and under 60% right. */
    val needsPractice: List<String>,
) {
    companion object {
        const val MIN_FOR_ADVICE = 5
        const val DAY_MS = 24L * 60 * 60 * 1000
    }
}

/** Pure functions that turn raw records into what the dashboard shows. */
object ProgressSummarizer {

    /** [zoneOffsetMs] gives the time-zone offset at an instant (use TimeZone.getOffset on a phone). */
    fun summarize(
        records: List<Record>,
        nowMs: Long,
        zoneOffsetMs: (Long) -> Int = { 0 },
    ): StudentSummary {
        fun day(ts: Long): Long = Math.floorDiv(ts + zoneOffsetMs(ts), StudentSummary.DAY_MS)
        val today = day(nowMs)

        val traced = records.filter { it.activity == Activity.TRACE }
            .groupBy { CursiveGlyphs.labelled(it.key) }.mapValues { (_, v) -> v.sumOf { it.total } }
            .toList().sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })

        fun score(list: List<Record>) = Score(list.sumOf { it.correct }, list.sumOf { it.total })

        val quiz = records.filter { it.activity == Activity.QUIZ }
        val byOp = quiz.groupBy { it.key }.mapValues { score(it.value) }
        val needs = byOp.filter { (_, s) -> s.total >= StudentSummary.MIN_FOR_ADVICE && s.percent < 60 }.keys.sorted()

        val activeDays = records.map { day(it.timestampMs) }.toSortedSet()
        val perDay = records.groupingBy { day(it.timestampMs) }.eachCount()
        val last7 = (6 downTo 0).map { perDay[today - it] ?: 0 }

        var streak = 0
        var d = if (today in activeDays) today else today - 1 // today may not have started yet
        while (d in activeDays) { streak++; d-- }

        return StudentSummary(
            totalSessions = records.size,
            lastActiveMs = records.maxOfOrNull { it.timestampMs },
            traced = traced,
            quizByOp = byOp,
            quizOverall = score(quiz),
            abacus = score(records.filter { it.activity == Activity.ABACUS }),
            last7Days = last7,
            streakDays = streak,
            needsPractice = needs,
        )
    }
}
