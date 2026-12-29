package com.example.kidstracer.features.learning

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject
import java.util.TimeZone

/** One of the three lessons of a day. */
data class DayStep(val part: Part, val pick: NextUp.Pick, val done: Boolean) {
    enum class Part(val label: String, val emoji: String) { REMEMBER("Remember", "⏰"), NEW("Something new", "✨"), GAME("A game", "🎲") }
}

/**
 * Three short lessons for today: something to remember, something new and a game. After that the app says it is enough.
 * The plan is chosen once a day and kept, so it does not change under a child's hands. A missed day loses nothing.
 */
class DayPlans(
    private val store: KeyValueStore,
    private val now: () -> Long = { System.currentTimeMillis() },
    private val zoneOffsetMs: (Long) -> Long = { TimeZone.getDefault().getOffset(it).toLong() },
) {
    fun today(content: Content, learner: String): List<DayStep> {
        val records = MasteryTracker(store, now).all(learner)
        val starts = Placement(store).all(learner); val plan = PlanBook(store).of(learner)?.journeys.orEmpty().toSet()
        // A new plan or starting place gives a new day, unless the child has already begun.
        val basis = starts + if (plan.isEmpty()) emptyMap() else mapOf(PLAN to plan.sorted().joinToString(" "))
        read(content, learner, records)?.let { (from, steps) -> if (from == basis || steps.any { it.done }) return steps }
        val picks = choose(content, records, now(), starts, plan)
        val a = JSONArray()
        picks.forEach { (part, p) -> a.put(JSONObject().put("part", part.name).put("j", p.journey.id).put("i", p.item.id).put("rev", p.revision).put("why", p.why)) }
        store.putString(key(learner), JSONObject().put("day", day(now())).put("t", now()).put("starts", JSONObject(basis)).put("steps", a).toString())
        return picks.map { (part, p) -> DayStep(part, p, false) }
    }

    /** Today's kept plan with the starting places it was made for, or null when there is none that still fits the lessons. */
    private fun read(content: Content, learner: String, records: Map<String, ItemRecord>): Pair<Map<String, String>, List<DayStep>>? = runCatching {
        val o = JSONObject(store.getString(key(learner)) ?: return null)
        if (o.getInt("day") != day(now())) return null
        val made = o.getLong("t"); val a = o.getJSONArray("steps"); val s = o.getJSONObject("starts")
        val steps = (0 until a.length()).map { a.getJSONObject(it) }.map { p ->
            val j = content.journey(p.getString("j"))!!; val i = j.items.first { it.id == p.getString("i") }
            // A finished lesson moves the date of its item, so nothing else has to be kept in step.
            DayStep(DayStep.Part.valueOf(p.getString("part")), NextUp.Pick(j, i, p.getBoolean("rev"), p.getString("why")), (records[i.id]?.lastSeenMs ?: 0L) > made)
        }
        s.keys().asSequence().associateWith { s.getString(it) } to steps
    }.getOrNull()

    fun forget(learner: String) = store.remove(key(learner))

    private fun key(learner: String) = "day_plan_v1_$learner"
    private fun day(t: Long): Int = ((t + zoneOffsetMs(t)) / MasteryTracker.DAY_MS).toInt()

    companion object {
        private const val PLAN = "#plan"
        /** Lessons that are played by ear or by swapping letters, from the easiest. */
        val GAMES = listOf("listening_games", "more_listening", "word_changes")

        fun choose(content: Content, records: Map<String, ItemRecord>, now: Long, starts: Map<String, String> = emptyMap(), plan: Set<String> = emptySet()): List<Pair<DayStep.Part, NextUp.Pick>> {
            val out = mutableListOf<Pair<DayStep.Part, NextUp.Pick>>()
            fun taken(id: String) = out.any { it.second.item.id == id }
            // 1. What is due. With nothing due, the weakest thing practised so far. On a first day there is nothing to remember, so there are two new things.
            val places = content.journeys.flatMap { j -> j.items.map { it.id to (j to it) } }.toMap()
            val known = records.filterKeys { it in places }
            if (known.values.any { it.dueMs in 1..now }) NextUp.pick(content, records, now, starts)?.let { out += DayStep.Part.REMEMBER to it }
            else known.values.minWithOrNull(compareBy({ it.level }, { it.lastSeenMs }))?.let { r ->
                val (j, i) = places.getValue(r.itemId)
                out += DayStep.Part.REMEMBER to NextUp.Pick(j, i, true, "Let's make this one stronger.")
            }
            // 2. The next new thing, as if nothing were due and the first part were done.
            repeat(2 - out.size) {
                val seen = known.mapValues { it.value.copy(dueMs = 0L) } +
                    out.filter { it.second.item.id !in known }.associate { (_, p) -> p.item.id to ItemRecord(p.item.id, Mastery.INTRODUCED, 0, 0, 0, 0, 0L, 0L, 0, emptyMap()) }
                NextUp.pick(content, seen, now, starts, plan)?.takeIf { !taken(it.item.id) }?.let { out += DayStep.Part.NEW to it }
            }
            // 3. A game the child is ready for, the one played least recently.
            val games = GAMES.filter { ready(content, it, known, starts) }.mapNotNull(content::journey)
            games.flatMap { j -> j.items.map { j to it } }.filter { !taken(it.second.id) }.minByOrNull { known[it.second.id]?.lastSeenMs ?: 0L }
                ?.let { (j, i) -> out += DayStep.Part.GAME to NextUp.Pick(j, i, false, "Time to play.") }
            return out
        }

        /** The first game is for everyone. A later one waits until the lessons before it were begun, or the starting check went past them. */
        private fun ready(content: Content, id: String, known: Map<String, ItemRecord>, starts: Map<String, String>): Boolean {
            if (id == GAMES.first()) return true
            val path = content.paths.firstOrNull { id in it.journeys } ?: return false
            val at = path.journeys.indexOf(id)
            val before = content.journey(path.journeys.getOrNull(at - 1) ?: return true)
            return path.journeys.indexOf(starts[path.id]) >= at || before?.items.orEmpty().any { it.id in known }
        }
    }
}
