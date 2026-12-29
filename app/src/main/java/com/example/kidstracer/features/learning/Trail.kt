package com.example.kidstracer.features.learning

/** The journeys of one subject as stops on a trail. Every stop is open: the owl only shows where to go next. */
data class TrailStop(val journey: Journey, val met: Int, val mastered: Int, val next: Boolean) {
    val finished: Boolean get() = met == journey.items.size

    /** For a screen reader, and for anyone who cannot tell the colours apart. */
    val spoken: String get() = "${journey.title}, $met of ${journey.items.size} done" + if (next) ", next stop" else ""
}

object Trail {
    /** [start] is the journey the starting check pointed to. The owl waits at the first stop from there that is not finished. */
    fun of(content: Content, path: LearningPath, records: Map<String, ItemRecord>, start: String? = null): List<TrailStop> {
        val journeys = path.journeys.mapNotNull(content::journey)
        val from = journeys.indexOfFirst { it.id == start }.coerceAtLeast(0)
        val next = (journeys.drop(from) + journeys.take(from)).firstOrNull { j -> j.items.any { it.id !in records } }
        return journeys.map { j -> TrailStop(j, j.items.count { it.id in records }, j.items.count { (records[it.id]?.level ?: Mastery.INTRODUCED) >= Mastery.MASTERED }, j == next) }
    }
}
