package com.example.kidstracer.features.progress

import java.util.TimeZone

/** One week of guided lessons. [newThings] counts things finished for the first time. */
data class Week(val fromMs: Long, val toMs: Long, val lessons: Int, val newThings: Int, val correct: Int, val answered: Int) {
    val percent: Int? get() = if (answered == 0) null else 100 * correct / answered
}

object WeekByWeek {
    const val WEEKS = 6
    private const val DAY = 24L * 3600 * 1000

    /**
     * The last [WEEKS] weeks, newest first. A week is seven whole days and the first one ends today, so it never looks empty
     * only because it is Monday. Weeks before the first lesson are left out; an empty week in between is shown, not hidden.
     */
    fun of(records: List<Record>, firstTimes: Collection<Long>, now: Long, zoneOffsetMs: (Long) -> Long = { TimeZone.getDefault().getOffset(it).toLong() }): List<Week> {
        fun day(t: Long) = Math.floorDiv(t + zoneOffsetMs(t), DAY)
        val today = day(now)
        fun week(t: Long) = Math.floorDiv(today - day(t), 7L).toInt()
        val lessons = records.filter { it.activity == Activity.LESSON && day(it.timestampMs) <= today }.groupBy { week(it.timestampMs) }
        val new = firstTimes.filter { day(it) <= today }.groupBy(::week)
        val oldest = lessons.keys.maxOrNull() ?: return emptyList()
        return (0..minOf(oldest, WEEKS - 1)).map { w ->
            val l = lessons[w].orEmpty()
            val last = today - 7L * w
            // Noon, so a change of clocks cannot move the date that is shown.
            fun noon(d: Long) = (d * DAY + DAY / 2).let { it - zoneOffsetMs(it) }
            Week(noon(last - 6), noon(last), l.size, new[w].orEmpty().size, l.sumOf { it.correct }, l.sumOf { it.total })
        }
    }
}
