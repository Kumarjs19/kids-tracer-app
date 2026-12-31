package com.example.kidstracer.features.learning

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.progress.Activity
import com.example.kidstracer.features.progress.ProgressRepository
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** What a child shows they can do. Kept apart, because knowing a letter does not mean being able to read with it. */
enum class Skill(val label: String) {
    LETTERS("Knows letters"),
    NUMBERS("Knows numbers"),
    COMPARING("Compares numbers"),
    TENS("Knows tens and ones"),
    NUMBER_LINE("Uses a number line"),
    PATTERNS("Finds number patterns"),
    /** Understanding: dots and little stories. Kept apart from [CALCULATING], because a child can do one without the other. */
    MATHS_PICTURES("Understands sums with pictures"),
    MATHS_STORIES("Understands maths stories"),
    CALCULATING("Calculates with numbers only"),
    /** Only from a real recording of the sound. */
    SOUNDS("Hears letter sounds"),
    /** Only from real recordings, with the letters hidden. */
    BLENDING("Blends sounds"),
    BUILDING("Builds words"),
    READING("Reads words"),
    SENTENCES("Understands sentences"),
    STORIES("Understands stories"),
    SORTING("Sorts and explains the world around us"),
    /** Rhymes, first sounds and word parts, all by ear with whole words. Not the same as [SOUNDS]. */
    LISTENING("Hears rhymes and parts of words"),
    /** the, is, on: words met so often that they are learned as wholes. */
    LITTLE_WORDS("Knows little words"),
    /** Only the first time a word is met. Afterwards it is [READING], since it could be known by heart. */
    NEW_WORDS("Reads words never seen before"),
    SHAPES("Knows shapes and measures"),
    /** Only the first time, and only without a picture. Afterwards it is [SENTENCES]. */
    NO_PICTURES("Reads sentences without picture clues"),
    EXPERIMENTS("Finds out and says why"),
    /** Whole words only, so not the same as [SOUNDS]. */
    TEAMS("Reads two letters as one sound"),
    TIME_MONEY("Tells the time and pays with coins"),
    ALGEBRA("Finds the number a shape stands for"),
    WORDS("Knows what words mean"),
    GRAMMAR("Puts words together the right way"),
    CALENDAR("Knows days, months and the calendar"),
    /** Heard only: the words are never shown. Not the same as [STORIES], which are read. */
    TALES("Understands a story by listening"),
    FRACTIONS("Knows halves and quarters");

    companion object {
        /**
         * The skill one answer is evidence of. [heard] is true when the child was asked with real recordings only.
         * Without them SOUND becomes "which letter does Ball start with" and BLEND shows the letters, so they prove other things.
         */
        fun of(kind: StepKind, item: LearningItem, heard: Boolean): Skill? = if (item.idea != null && kind in item.idea.steps) NumberIdeas.skill(kind, item.idea) else when (kind) {
            StepKind.COUNT -> NUMBERS
            StepKind.FIND, StepKind.RECALL -> if (item.story != null) STORIES else if (item.quantity > 0) NUMBERS else LETTERS
            StepKind.COMPARE -> COMPARING
            StepKind.ABACUS -> TENS
            StepKind.SHOW -> MATHS_PICTURES
            StepKind.PROBLEM -> MATHS_STORIES
            StepKind.SUM, StepKind.MISSING -> CALCULATING
            StepKind.SOUND -> if (heard) SOUNDS else LETTERS
            StepKind.BLEND -> if (heard) BLENDING else READING
            StepKind.BUILD, StepKind.CHANGE, StepKind.SPLIT -> BUILDING
            StepKind.DECODE -> NEW_WORDS
            StepKind.GAP -> LITTLE_WORDS
            StepKind.TRUTH -> NO_PICTURES
            StepKind.GEOMETRY -> SHAPES
            StepKind.ALGEBRA -> ALGEBRA
            StepKind.TENS_ONES -> TENS
            StepKind.GROUPS -> CALCULATING
            StepKind.QUIZ -> item.quiz?.skill
            StepKind.CALENDAR -> CALENDAR
            StepKind.WHERE -> GRAMMAR
            StepKind.SIGNS -> COMPARING
            StepKind.PARTS -> FRACTIONS
            StepKind.STAGES -> SORTING
            StepKind.TEAM, StepKind.TEAM_READ -> TEAMS
            StepKind.CLOCK, StepKind.SET_CLOCK, StepKind.PAY, StepKind.LATER -> TIME_MONEY
            StepKind.LAY, StepKind.DIFFER, StepKind.ORDER, StepKind.TURNED -> SHAPES
            StepKind.WATCH, StepKind.EXPLAIN, StepKind.APPLY -> EXPERIMENTS
            StepKind.READ, StepKind.HEAR -> if (item.gap != null) LITTLE_WORDS else READING
            StepKind.SENTENCE -> SENTENCES
            StepKind.ANSWER -> if (item.story != null) STORIES else SENTENCES
            StepKind.SORT, StepKind.ODD_ONE, StepKind.PLACE -> item.sorting?.skill ?: SORTING
            StepKind.MEET, StepKind.TRACE, StepKind.STORY, StepKind.PREDICT -> null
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
data class StepAnswer(val kind: StepKind, val skill: Skill?, val correct: Boolean, /** What a wrong answer looked like, when that is clear. */ val slip: Slip? = null,
    /** Which word or sentence of the step this was. Most steps have only one. */
    val part: Int = 0,
    /** Whether this one answer needed help. Null where only the step as a whole is known, see [LessonAttempt.hinted]. */
    val helped: Boolean? = null,
)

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
    /** What the child guessed before an experiment. Shown again afterwards, and never marked. */
    val guess: String = "",
) {
    val kind: StepKind? get() = steps.getOrNull(step)

    /** Only the first answer to each part of a step counts, also when the step is shown again after a restart. */
    fun answer(kind: StepKind, skill: Skill?, correct: Boolean, slip: Slip? = null, part: Int = 0, helped: Boolean? = null): LessonAttempt =
        if (answers.any { it.kind == kind && it.part == part }) this else copy(answers = answers + StepAnswer(kind, skill, correct, slip.takeIf { !correct }, part, helped))

    fun helped(a: StepAnswer): Boolean = a.helped ?: (a.kind in hinted)

    fun hint(kind: StepKind): LessonAttempt = copy(hinted = hinted + kind)
    fun next(): LessonAttempt = copy(step = (step + 1).coerceAtMost(steps.size))

    fun outcome(): LessonOutcome = LessonOutcome(itemId, answers.map { it.correct }, hinted.size, traced, this, Skill.neededFor(steps))
}

/** Keeps the last few lessons each child has opened, so looking at another lesson does not wipe a mistake in this one. */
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
        val old = all(learner).firstOrNull { it.itemId == itemId && it.steps == steps && it.revision == revision }
        if (old != null) {
            if (old.id == onScreen) return old
            if (!old.done && now() - old.updatedMs in 0 until MasteryTracker.SITTING_MS) return old
        }
        val id = newId()
        return LessonAttempt(id, itemId, revision, steps, id.hashCode().toLong(), now()).also { save(learner, it) }
    }

    /** The newest comes first. Only one lesson is kept for each item. */
    fun save(learner: String, a: LessonAttempt) {
        val keep = (listOf(a.copy(updatedMs = now())) + all(learner).filter { it.itemId != a.itemId }).take(MAX_KEPT)
        store.putString(key(learner), JSONArray(keep.map(::write)).toString())
    }

    /** Saved lessons, newest first. One that cannot be read is left out. */
    fun all(learner: String): List<LessonAttempt> {
        val a = try { JSONArray(store.getString(key(learner)) ?: return emptyList()) } catch (e: Exception) { return emptyList() }
        return (0 until a.length()).mapNotNull { i -> runCatching { read(a.getJSONObject(i)) }.getOrNull() }
    }

    private fun write(a: LessonAttempt): JSONObject {
        val answers = JSONArray()
        a.answers.forEach { answers.put(JSONObject().put("k", it.kind.name).put("s", it.skill?.name ?: "").put("ok", it.correct).put("slip", it.slip?.name ?: "").put("p", it.part).also { o -> it.helped?.let { h -> o.put("h", h) } }) }
        return JSONObject()
            .put("id", a.id).put("item", a.itemId).put("rev", a.revision).put("steps", JSONArray(a.steps.map { it.name }))
            .put("seed", a.seed).put("t", a.updatedMs).put("step", a.step).put("answers", answers)
            .put("hinted", JSONArray(a.hinted.map { it.name })).put("traced", a.traced).put("done", a.done).put("guess", a.guess)
    }

    private fun read(o: JSONObject): LessonAttempt {
        fun kinds(name: String) = o.getJSONArray(name).let { a -> (0 until a.length()).map { StepKind.valueOf(a.getString(it)) } }
        val answers = o.getJSONArray("answers")
        return LessonAttempt(
            o.getString("id"), o.getString("item"), o.getBoolean("rev"), kinds("steps"), o.getLong("seed"), o.getLong("t"), o.getInt("step"),
            (0 until answers.length()).map { i ->
                val r = answers.getJSONObject(i)
                StepAnswer(StepKind.valueOf(r.getString("k")), r.getString("s").takeIf { it.isNotEmpty() }?.let { Skill.valueOf(it) }, r.getBoolean("ok"),
                    Slip.values().firstOrNull { it.name == r.optString("slip") }, r.optInt("p"), if (r.has("h")) r.getBoolean("h") else null)
            },
            kinds("hinted").toSet(), o.getBoolean("traced"), o.getBoolean("done"), o.optString("guess"),
        )
    }

    fun forget(learner: String) = store.remove(key(learner))

    private fun key(learner: String) = "attempts_v2_$learner"

    private companion object {
        const val MAX_KEPT = 5
    }
}

/** Counts a finished lesson exactly once, in every place that keeps a record of it. */
class LessonRecorder(private val store: KeyValueStore, private val now: () -> Long = { System.currentTimeMillis() }) {
    /** [earned] is null when the lesson was counted before, so nothing is celebrated twice. */
    data class Finished(val attempt: LessonAttempt, val record: ItemRecord, val earned: RewardBook.Earned?)

    /** Everything is written in one go, so stopping half way leaves the lesson unfinished rather than half counted. */
    fun finish(learner: String, attempt: LessonAttempt): Finished = store.together { s ->
        val record = MasteryTracker(s, now).apply(learner, attempt.outcome())
        if (attempt.done) return@together Finished(attempt, record, null)
        val done = attempt.copy(done = true)
        val earned = if (attempt.answers.isEmpty()) null else {
            ProgressRepository(s, now).record(Activity.LESSON, attempt.itemId, attempt.answers.count { it.correct }, attempt.answers.size, learner)
            RewardBook(s, now).lessonFinished(learner, attempt.itemId, attempt.id)
        }
        LessonAttempts(s, now).save(learner, done)
        Finished(done, record, earned)
    }
}
