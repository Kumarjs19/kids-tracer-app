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
    /** "answer" counts every mistake; the names of [Slip] count the ones that look like something. */
    val mistakes: Map<String, Int>,
    /** When a lesson last counted towards the streak. */
    val creditMs: Long = 0L,
    /** The child has traced it to the end at least once. Kept apart from [level], which is about knowing, not hand skill. */
    val traced: Boolean = false,
    /** What each skill looks like for this item. Empty for lessons done before skills were kept apart. */
    val skills: Map<Skill, SkillRecord> = emptyMap(),
    /** The last lesson counted, so the same one is never counted twice. */
    val lastAttempt: String = "",
)

/** How one skill is going for one item. */
data class SkillRecord(val attempts: Int, val correct: Int, val streak: Int, val creditMs: Long, val level: Mastery,
    /** Of [correct]: right, but only after a hint or after having it read aloud. */
    val helped: Int = 0,
) {
    companion object {
        /** Right again this long after the last time counts as remembered. */
        const val RETAIN_MS = 3 * MasteryTracker.DAY_MS

        /** The same ladder as a whole item: alone three times, on different occasions, is Mastered. */
        fun after(old: SkillRecord?, answers: List<Boolean>, alone: Boolean, now: Long, helped: Int = 0): SkillRecord {
            val gap = if (old == null) 0L else now - old.creditMs
            val same = old != null && old.streak > 0 && gap in 0 until MasteryTracker.SITTING_MS
            val streak = if (!alone) 0 else if (old != null && same) old.streak else (old?.streak ?: 0) + 1
            val level = when {
                old == null -> Mastery.PRACTISING
                !alone -> minOf(old.level, Mastery.DEVELOPING)
                old.level >= Mastery.MASTERED -> if (old.streak > 0 && gap >= RETAIN_MS) Mastery.RETAINED else old.level
                streak >= 3 -> Mastery.MASTERED
                streak == 2 -> Mastery.DEVELOPING
                else -> old.level
            }
            val credit = if (alone && !same) now else old?.creditMs ?: 0L
            return SkillRecord((old?.attempts ?: 0) + answers.size, (old?.correct ?: 0) + answers.count { it }, streak, credit, level, (old?.helped ?: 0) + helped)
        }
    }
}

/** The result of one lesson on one item. */
data class LessonOutcome(
    val itemId: String, val answers: List<Boolean>, val hints: Int, val traced: Boolean,
    /** Where the answers came from, when they are known step by step. */
    val attempt: LessonAttempt? = null,
    /** The item cannot rise to Mastered before this skill has. */
    val needs: Skill? = null,
)

/**
 * Turns lesson results into a mastery level and a revision date. Rules:
 *  - a first lesson makes an item Practising;
 *  - two lessons in a row with no hints and all correct make it Developing, three Mastered, but repeats in
 *    one sitting count once: straight after a lesson a child copies from memory of the last minute;
 *  - anything met but not yet Mastered comes back the next day;
 *  - a Mastered item is revised after 1, 3, 7, 14, then 30 days; getting a revision right after a
 *    real gap makes it Retained; getting it wrong sends it back to Developing and revises it again soon;
 *  - a lesson with no answers proves nothing, so it changes no level and no date;
 *  - a lesson about sounds stays Developing until the sounds themselves were heard and known, see [LessonOutcome.needs].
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
        val attemptId = o.attempt?.id.orEmpty()
        if (old != null && attemptId.isNotEmpty() && old.lastAttempt == attemptId) return old
        if (o.answers.isEmpty()) return old ?: ItemRecord(o.itemId, Mastery.INTRODUCED, 0, 0, 0, 0, t, 0L, 0, emptyMap())
        val skills = (old?.skills ?: emptyMap()).toMutableMap()
        o.attempt?.answers?.filter { it.skill != null }?.groupBy { it.skill!! }?.forEach { (skill, list) ->
            // Understanding a story that was read aloud is listening, so it is not reading alone.
            val readAloud = skill == Skill.STORIES && StepKind.STORY in o.attempt.hinted
            val alone = !readAloud && list.all { it.correct && it.kind !in o.attempt.hinted }
            skills[skill] = SkillRecord.after(skills[skill], list.map { it.correct }, alone, t, list.count { it.correct && (readAloud || it.kind in o.attempt.hinted) })
        }
        val unproven = o.needs != null && (skills[o.needs]?.level ?: Mastery.INTRODUCED) < Mastery.MASTERED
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
        o.attempt?.answers?.mapNotNull { it.slip }?.forEach { mistakes[it.name] = (mistakes[it.name] ?: 0) + 1 }
        val before = old?.level
        var reviews = old?.reviews ?: 0
        var due = old?.dueMs ?: 0L
        var level: Mastery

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
                level = if (reviews >= 2 && !unproven) Mastery.RETAINED else maxOf(before, Mastery.MASTERED)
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
            if (unproven && level >= Mastery.MASTERED) {
                // Everything else is known, so wait longer and longer instead of asking again every day.
                level = Mastery.DEVELOPING
                due = t + GAPS_DAYS[(streak - 2).coerceIn(0, GAPS_DAYS.lastIndex)] * DAY_MS
            }
        }
        val rec = ItemRecord(
            o.itemId, level, streak, (old?.attempts ?: 0) + o.answers.size,
            (old?.correct ?: 0) + o.answers.count { it }, (old?.hintsUsed ?: 0) + o.hints, t, due, reviews, mistakes,
            credit, o.traced || old?.traced == true, skills, attemptId,
        )
        map[o.itemId] = rec
        write(learner, map)
        return rec
    }

    /** Makes these ready for revision at once. Levels stay as they are. */
    fun practiseNow(learner: String, ids: Set<String>) {
        if (ids.isEmpty()) return
        write(learner, read(learner).mapValues { (id, r) -> if (id in ids) r.copy(dueMs = now()) else r })
    }

    /** Deletes everything known about a learner. */
    fun forget(learner: String) = store.remove(key(learner))

    private fun key(learner: String) = "mastery_v1_$learner"

    private fun read(learner: String): Map<String, ItemRecord> {
        val json = store.getString(key(learner)) ?: return emptyMap()
        val arr = try { JSONArray(json) } catch (e: Exception) { return emptyMap() }
        // One damaged record must not take the others with it.
        return (0 until arr.length()).mapNotNull { i -> runCatching {
                val o = arr.getJSONObject(i)
                val mistakes = HashMap<String, Int>()
                o.optInt("mk_answer").takeIf { it > 0 }?.let { mistakes["answer"] = it }
                o.optJSONObject("slips")?.let { s -> Slip.values().forEach { k -> s.optInt(k.name).takeIf { it > 0 }?.let { mistakes[k.name] = it } } }
                val id = o.getString("id")
                id to ItemRecord(
                    id, runCatching { Mastery.valueOf(o.getString("lv")) }.getOrDefault(Mastery.INTRODUCED),
                    o.optInt("st"), o.optInt("at"), o.optInt("ok"), o.optInt("hi"),
                    o.optLong("ls"), o.optLong("du"), o.optInt("rv"), mistakes,
                    o.optLong("cr"), o.optBoolean("tr"), readSkills(o.optJSONObject("sk")), o.optString("la"),
                )
            }.getOrNull() }.toMap()
    }

    private fun readSkills(o: JSONObject?): Map<Skill, SkillRecord> = if (o == null) emptyMap() else Skill.values().mapNotNull { s ->
        runCatching {
            val a = o.optJSONArray(s.name) ?: return@mapNotNull null
            s to SkillRecord(a.getInt(0), a.getInt(1), a.getInt(2), a.getLong(3), Mastery.valueOf(a.getString(4)), a.optInt(5))
        }.getOrNull()
    }.toMap()

    private fun write(learner: String, map: Map<String, ItemRecord>) {
        val arr = JSONArray()
        map.values.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.itemId); put("lv", r.level.name); put("st", r.streak); put("at", r.attempts)
                put("ok", r.correct); put("hi", r.hintsUsed); put("ls", r.lastSeenMs); put("du", r.dueMs); put("rv", r.reviews)
                put("mk_answer", r.mistakes["answer"] ?: 0); put("slips", JSONObject(r.mistakes - "answer")); put("cr", r.creditMs); put("tr", r.traced)
                put("la", r.lastAttempt)
                if (r.skills.isNotEmpty()) put("sk", JSONObject().also { sk ->
                    r.skills.forEach { (s, k) -> sk.put(s.name, JSONArray(listOf(k.attempts, k.correct, k.streak, k.creditMs, k.level.name, k.helped))) }
                })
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
