package com.example.kidstracer.features.learning

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject
import java.util.TimeZone

/**
 * Rewards that follow effort, never speed and never punish. A sticker is earned by finishing a lesson, kept for ever,
 * and turns gold when the child can do the item alone. A "day played" count only goes up: missing a day loses nothing.
 */
class RewardBook(
    private val store: KeyValueStore,
    private val now: () -> Long = { System.currentTimeMillis() },
    private val zoneOffsetMs: (Long) -> Long = { TimeZone.getDefault().getOffset(it).toLong() },
) {
    data class Sticker(val itemId: String, val earnedMs: Long)

    /** What finishing a lesson changed, so the screen can celebrate the right thing. */
    data class Earned(val newSticker: Boolean, val doneToday: Int, val goalReachedNow: Boolean, val newDay: Boolean)

    fun stickers(learner: String): Map<String, Sticker> {
        val json = store.getString("stickers_v1_$learner") ?: return emptyMap()
        val a = try { JSONArray(json) } catch (e: Exception) { return emptyMap() }
        // One damaged sticker must not lose the others.
        return (0 until a.length()).mapNotNull { i ->
            runCatching { a.getJSONObject(i).let { it.getString("id") to Sticker(it.getString("id"), it.optLong("t")) } }.getOrNull()
        }.toMap()
    }

    fun doneToday(learner: String): Int =
        if (store.getInt("rw_day_$learner", -1) == today()) store.getInt("rw_today_$learner", 0) else 0

    fun daysPlayed(learner: String): Int = store.getInt("rw_days_$learner", 0)

    /** [attemptId] names the lesson, so the same one is never rewarded twice. */
    fun lessonFinished(learner: String, itemId: String, attemptId: String = ""): Earned {
        if (attemptId.isNotEmpty()) {
            if (store.getString("rw_last_$learner") == attemptId) return Earned(false, doneToday(learner), false, false)
            store.putString("rw_last_$learner", attemptId)
        }
        val map = stickers(learner).toMutableMap()
        val isNew = itemId !in map
        if (isNew) {
            map[itemId] = Sticker(itemId, now())
            val a = JSONArray()
            map.values.forEach { a.put(JSONObject().put("id", it.itemId).put("t", it.earnedMs)) }
            store.putString("stickers_v1_$learner", a.toString())
        }
        val day = today()
        val newDay = store.getInt("rw_day_$learner", -1) != day
        val before = if (newDay) 0 else store.getInt("rw_today_$learner", 0)
        if (newDay) { store.putInt("rw_day_$learner", day); store.putInt("rw_days_$learner", daysPlayed(learner) + 1) }
        store.putInt("rw_today_$learner", before + 1)
        return Earned(isNew, before + 1, before < DAILY_GOAL && before + 1 >= DAILY_GOAL, newDay)
    }

    /** Deletes a learner's stickers and day counts. */
    fun forget(learner: String) =
        listOf("stickers_v1_", "rw_day_", "rw_today_", "rw_days_", "rw_last_").forEach { store.remove(it + learner) }

    private fun today(): Int { val t = now(); return ((t + zoneOffsetMs(t)) / MasteryTracker.DAY_MS).toInt() }

    companion object { const val DAILY_GOAL = 3 }
}

/** Picks the one thing to do next, so a child never has to choose from a menu. */
object NextUp {
    data class Pick(val journey: Journey, val item: LearningItem, val revision: Boolean)

    fun pick(content: Content, records: Map<String, ItemRecord>, now: Long): Pick? {
        fun find(id: String) = content.journeys.firstNotNullOfOrNull { j -> j.items.firstOrNull { it.id == id }?.let { j to it } }
        // 1. Something ready to be remembered again.
        records.values.filter { it.dueMs in 1..now }.sortedBy { it.dueMs }.firstNotNullOfOrNull { find(it.itemId) }
            ?.let { return Pick(it.first, it.second, true) }
        // 2. The next new item in the journey they used last, else the first journey with something new.
        val lastJourney = records.values.maxByOrNull { it.lastSeenMs }?.let { find(it.itemId)?.first }
        val order = listOfNotNull(lastJourney) + content.journeys.filter { it != lastJourney }
        for (j in order) j.items.firstOrNull { it.id !in records }?.let { return Pick(j, it, false) }
        // 3. Everything has been met: practise the weakest.
        return content.journeys.flatMap { j -> j.items.map { j to it } }
            .minByOrNull { (_, i) -> records[i.id]?.level?.ordinal ?: -1 }?.let { Pick(it.first, it.second, false) }
    }
}
