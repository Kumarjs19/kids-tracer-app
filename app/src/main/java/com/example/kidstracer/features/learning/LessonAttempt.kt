package com.example.kidstracer.features.learning

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** What a child shows they can do. Kept apart, because knowing a letter does not mean being able to read with it. */
enum class Skill(val label: String) {
    LETTERS("Knows letters"),
    NUMBERS("Knows numbers"),
    /** Only from a real recording of the sound. */
    SOUNDS("Hears letter sounds"),
    /** Only from real recordings, with the letters hidden. */
    BLENDING("Blends sounds"),
    BUILDING("Builds words"),
    READING("Reads words");

    companion object {
        /**
         * The skill one answer is evidence of. [heard] is true when the child was asked with real recordings only.
         * Without them SOUND becomes "which letter does Ball start with" and BLEND shows the letters, so they prove other things.
         */
        fun of(kind: StepKind, item: LearningItem, heard: Boolean): Skill? = when (kind) {
            StepKind.COUNT -> NUMBERS
            StepKind.FIND, StepKind.RECALL -> if (item.quantity > 0) NUMBERS else LETTERS
            StepKind.SOUND -> if (heard) SOUNDS else LETTERS
            StepKind.BLEND -> if (heard) BLENDING else READING
            StepKind.BUILD -> BUILDING
            StepKind.READ -> READING
            StepKind.MEET, StepKind.TRACE -> null
        }

        /** The skill a lesson is really about. Its item cannot be Mastered until this one is. */
        fun neededFor(steps: List<StepKind>): Skill? = when {
            StepKind.SOUND in steps -> SOUNDS
            StepKind.BLEND in steps -> BLENDING
            else -> null
        }
    }
}

/** The first answer to one step. */
data class StepAnswer(val kind: StepKind, val skill: Skill?, val correct: Boolean)

/** One run through a lesson. It is saved after every change, so closing the app loses nothing and hides no mistake. */
data class LessonAttempt(
    val id: String,
    val itemId: String,
    val revision: Boolean,
    val steps: List<StepKind>,
    /** Makes the same questions again when the lesson is reopened. */
    val seed: Long,
    val updatedMs: Long,
    val step: Int = 0,
    val answers: List<StepAnswer> = emptyList(),
    /** Steps where the child asked for a hint. */
    val hinted: Set<StepKind> = emptySet(),
    val traced: Boolean = false,
    /** Already counted. */
    val done: Boolean = false,
) {
    val kind: StepKind? get() = steps.getOrNull(step)

    /** Only the first answer to a step counts, also when the step is shown again after a restart. */
    fun answer(kind: StepKind, skill: Skill?, correct: Boolean): LessonAttempt =
        if (answers.any { it.kind == kind }) this else copy(answers = answers + StepAnswer(kind, skill, correct))

    fun hint(kind: StepKind): LessonAttempt = copy(hinted = hinted + kind)
    fun next(): LessonAttempt = copy(step = (step + 1).coerceAtMost(steps.size))

    fun outcome(): LessonOutcome = LessonOutcome(itemId, answers.map { it.correct }, hinted.size, traced, this, Skill.neededFor(steps))
}

/** Keeps the lesson each child is in the middle of. One per child: starting another lesson replaces it. */
class LessonAttempts(
    private val store: KeyValueStore,
    private val now: () -> Long = { System.currentTimeMillis() },
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    /**
     * Carries on the saved lesson when it is the one on screen ([onScreen] is its id), or the same unfinished lesson
     * from this sitting. Otherwise starts a new one.
     */
    fun open(learner: String, itemId: String, revision: Boolean, steps: List<StepKind>, onScreen: String = ""): LessonAttempt {
        val old = load(learner)?.takeIf { it.itemId == itemId && it.steps == steps && it.revision == revision }
        if (old != null) {
            if (old.id == onScreen) return old
            if (!old.done && now() - old.updatedMs in 0 until MasteryTracker.SITTING_MS) return old
        }
        val id = newId()
        return LessonAttempt(id, itemId, revision, steps, id.hashCode().toLong(), now()).also { save(learner, it) }
    }

    fun save(learner: String, a: LessonAttempt) {
        val answers = JSONArray()
        a.answers.forEach { answers.put(JSONObject().put("k", it.kind.name).put("s", it.skill?.name ?: "").put("ok", it.correct)) }
        store.putString(key(learner), JSONObject()
            .put("id", a.id).put("item", a.itemId).put("rev", a.revision).put("steps", JSONArray(a.steps.map { it.name }))
            .put("seed", a.seed).put("t", now()).put("step", a.step).put("answers", answers)
            .put("hinted", JSONArray(a.hinted.map { it.name })).put("traced", a.traced).put("done", a.done).toString())
    }

    /** Null when there is none, or when it cannot be read. */
    fun load(learner: String): LessonAttempt? = runCatching {
        val o = JSONObject(store.getString(key(learner)) ?: return null)
        fun kinds(name: String) = o.getJSONArray(name).let { a -> (0 until a.length()).map { StepKind.valueOf(a.getString(it)) } }
        val answers = o.getJSONArray("answers")
        LessonAttempt(
            o.getString("id"), o.getString("item"), o.getBoolean("rev"), kinds("steps"), o.getLong("seed"), o.getLong("t"), o.getInt("step"),
            (0 until answers.length()).map { i ->
                val r = answers.getJSONObject(i)
                StepAnswer(StepKind.valueOf(r.getString("k")), r.getString("s").takeIf { it.isNotEmpty() }?.let { Skill.valueOf(it) }, r.getBoolean("ok"))
            },
            kinds("hinted").toSet(), o.getBoolean("traced"), o.getBoolean("done"),
        )
    }.getOrNull()

    fun forget(learner: String) = store.remove(key(learner))

    private fun key(learner: String) = "attempt_v1_$learner"
}

/** Counts a finished lesson exactly once, in every place that keeps a record of it. */
class LessonRecorder(private val store: KeyValueStore, private val now: () -> Long = { System.currentTimeMillis() }) {
    /** [earned] is null when the lesson was counted before, so nothing is celebrated twice. */
    data class Finished(val attempt: LessonAttempt, val record: ItemRecord, val earned: RewardBook.Earned?)

    fun finish(learner: String, attempt: LessonAttempt, addToHistory: (correct: Int, total: Int) -> Unit): Finished {
        val tracker = MasteryTracker(store, now)
        // Applying the same attempt again changes nothing, so a crash half way through is safe.
        val record = tracker.apply(learner, attempt.outcome())
        if (attempt.done) return Finished(attempt, record, null)
        val done = attempt.copy(done = true)
        val earned = if (attempt.answers.isEmpty()) null else {
            addToHistory(attempt.answers.count { it.correct }, attempt.answers.size)
            RewardBook(store, now).lessonFinished(learner, attempt.itemId, attempt.id)
        }
        LessonAttempts(store, now).save(learner, done)
        return Finished(done, record, earned)
    }
}
