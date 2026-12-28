package com.example.kidstracer.features.learning

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject

/** What we know about one learner and one item. */
data class ItemRecord(
    val itemId: String,
    val level: Mastery,
    /** Right answers in a row without a hint. */
    val streak: Int,
    val attempts: Int,
    val correct: Int,
    val hintsUsed: Int,
    val lastSeenMs: Long,
    /** When it should be revised. 0 = no revision needed yet. */
    val dueMs: Long,
    /** How many successful spaced revisions so far (picks the next gap). */
    val reviews: Int,
    /** Mistakes by kind of step, for the parent's "where it goes wrong" view. */
    val mistakes: Map<String, Int>,
    /** When a lesson last counted towards the streak. */
    val creditMs: Long = 0L,
    /** The child has traced it to the end at least once. Kept apart from [level], which is about knowing, not hand skill. */
    val traced: Boolean = false,
)

/** The result of one lesson on one item. */
data class LessonOutcome(val itemId: String, val answers: List<Boolean>, val hints: Int, val traced: Boolean)

/**
 * Turns lesson results into a mastery level and a revision date. Rules:
 *  - a first lesson makes an item Practising;
 *  - two lessons in a row with no hints and all correct make it Developing, three Mastered, but repeats in
 *    one sitting count once: straight after a lesson a child copies from memory of the last minute;
 *  - anything met but not yet Mastered comes back the next day;
 *  - a Mastered item is revised after 1, 3, 7, 14, then 30 days; getting a revision right after a
 *    real gap makes it Retained; getting it wrong sends it back to Developing and revises it again soon.
 */
class MasteryTracker(
    private val store: KeyValueStore,
    private val now: () -> Long = { System.currentTimeMillis() },
) {
    fun record(learner: String, itemId: String): ItemRecord? = all(learner)[itemId]

    fun all(learner: String): Map<String, ItemRecord> = read(learner)

    fun levelOf(learner: String, itemId: String): Mastery? = record(learner, itemId)?.level

    /** Items due for revision now, most overdue first. */
    fun due(learner: String): List<ItemRecord> =
        all(learner).values.filter { it.dueMs in 1..now() }.sortedBy { it.dueMs }

    fun apply(learner: String, o: LessonOutcome): ItemRecord {
        val map = read(learner).toMutableMap()
        val old = map[o.itemId]
        val t = now()
        val perfect = o.answers.isNotEmpty() && o.answers.all { it } && o.hints == 0
        val wrong = o.answers.count { !it }
        val sameSitting = old != null && old.streak > 0 && t - old.creditMs in 0 until SITTING_MS
        val streak = when {
            !perfect -> 0
            old != null && sameSitting -> old.streak
            else -> (old?.streak ?: 0) + 1
        }
        val credit = if (perfect && !sameSitting) t else old?.creditMs ?: 0L
        val mistakes = (old?.mistakes ?: emptyMap()).toMutableMap()
        if (wrong > 0) mistakes["answer"] = (mistakes["answer"] ?: 0) + wrong
        val before = old?.level
        var reviews = old?.reviews ?: 0
        var due = old?.dueMs ?: 0L
        val level: Mastery

        if (before == null) {
            // One lesson never proves understanding.
            level = Mastery.PRACTISING
            due = t + DAY_MS
        } else if (!perfect) {
            level = when {
                before >= Mastery.MASTERED -> Mastery.DEVELOPING   // forgot something: back a step, revise soon
                before == Mastery.INTRODUCED -> Mastery.PRACTISING
                else -> before
            }
            if (before >= Mastery.MASTERED) reviews = 0
            due = if (level >= Mastery.DEVELOPING) t + SOON_MS else t + DAY_MS
        } else if (before >= Mastery.MASTERED) {
            if (due in 1..t) {
                // A revision that came after the planned gap, answered alone: remembered.
                reviews++
                level = if (reviews >= 2) Mastery.RETAINED else Mastery.MASTERED
                due = t + GAPS_DAYS[reviews.coerceAtMost(GAPS_DAYS.lastIndex)] * DAY_MS
            } else level = before          // practised early: nothing changes
        } else {
            level = when {
                streak >= 3 -> Mastery.MASTERED
                streak == 2 -> maxOf(before, Mastery.DEVELOPING)
                else -> maxOf(before, Mastery.PRACTISING)
            }
            due = when {
                level >= Mastery.MASTERED -> { reviews = 0; t + GAPS_DAYS[0] * DAY_MS }
                else -> t + DAY_MS
            }
        }
        val rec = ItemRecord(
            o.itemId, level, streak, (old?.attempts ?: 0) + o.answers.size,
            (old?.correct ?: 0) + o.answers.count { it }, (old?.hintsUsed ?: 0) + o.hints, t, due, reviews, mistakes,
            credit, o.traced || old?.traced == true,
        )
        map[o.itemId] = rec
        write(learner, map)
        return rec
    }

    /** Deletes everything known about a learner. */
    fun forget(learner: String) = store.remove(key(learner))

    private fun key(learner: String) = "mastery_v1_$learner"

    private fun read(learner: String): Map<String, ItemRecord> {
        val json = store.getString(key(learner)) ?: return emptyMap()
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).associate { i ->
                val o = arr.getJSONObject(i)
                val mistakes = HashMap<String, Int>()
                o.optInt("mk_answer").takeIf { it > 0 }?.let { mistakes["answer"] = it }
                val id = o.getString("id")
                id to ItemRecord(
                    id, runCatching { Mastery.valueOf(o.getString("lv")) }.getOrDefault(Mastery.INTRODUCED),
                    o.optInt("st"), o.optInt("at"), o.optInt("ok"), o.optInt("hi"),
                    o.optLong("ls"), o.optLong("du"), o.optInt("rv"), mistakes,
                    o.optLong("cr"), o.optBoolean("tr"),
                )
            }
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun write(learner: String, map: Map<String, ItemRecord>) {
        val arr = JSONArray()
        map.values.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.itemId); put("lv", r.level.name); put("st", r.streak); put("at", r.attempts)
                put("ok", r.correct); put("hi", r.hintsUsed); put("ls", r.lastSeenMs); put("du", r.dueMs); put("rv", r.reviews)
                put("mk_answer", r.mistakes["answer"] ?: 0); put("cr", r.creditMs); put("tr", r.traced)
            })
        }
        store.putString(key(learner), arr.toString())
    }

    companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
        /** Lessons closer together than this are one sitting. */
        const val SITTING_MS = 4L * 60 * 60 * 1000
        const val SOON_MS = 10L * 60 * 1000
        val GAPS_DAYS = listOf(1, 3, 7, 14, 30)
    }
}
