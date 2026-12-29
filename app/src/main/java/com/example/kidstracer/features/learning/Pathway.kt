package com.example.kidstracer.features.learning

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.json.JSONObject
import kotlin.random.Random

/** The journeys of one subject, from the easiest to the hardest. */
data class LearningPath(val id: String, val title: String, val emoji: String, val journeys: List<String>,
    /** Lessons in a row before the next path gets a turn. */
    val turn: Int = TURN,
) {
    companion object { const val TURN = 3 }
}

/** Where each child starts on each path, found by [StartCheck]. It only chooses what comes next: it is never counted as mastery. */
class Placement(private val store: KeyValueStore) {
    /** Path id to the journey the child starts at. A path that was never checked is left out. */
    fun all(learner: String): Map<String, String> = runCatching {
        val o = JSONObject(store.getString(key(learner)) ?: return emptyMap())
        o.keys().asSequence().associateWith { o.getString(it) }
    }.getOrDefault(emptyMap())

    fun save(learner: String, path: String, journey: String) =
        store.putString(key(learner), JSONObject(all(learner) + (path to journey)).toString())

    fun forget(learner: String) = store.remove(key(learner))

    private fun key(learner: String) = "placement_v1_$learner"
}

/**
 * A short check of what a child already knows. It asks [PER_STAGE] questions from the harder half of a journey and moves to
 * the next journey only when all are right, so it ends at the first thing that is not known yet. No hints, and no "wrong".
 */
data class StartCheck(val path: LearningPath, val seed: Long, val stage: Int = 0, val asked: Int = 0, val done: Boolean = false) {

    private fun Content.at(n: Int) = path.journeys.getOrNull(n)?.let(::journey)

    /** The question to ask now, or null when the check is over. */
    fun question(content: Content): Question? {
        if (done) return null
        val j = content.at(stage) ?: return null
        val rnd = Random(seed * 31 + stage)
        val item = j.items.drop(j.items.size / 2).shuffled(rnd)[asked]
        val steps = kinds(j, item)
        return QuestionFactory.forStep(steps[rnd.nextInt(steps.size)], item, j.items, Random(seed * 31 + stage * PER_STAGE + asked), seed + asked)
    }

    fun answer(content: Content, right: Boolean): StartCheck {
        if (done) return this
        if (!right) return copy(done = true)
        if (asked + 1 < PER_STAGE) return copy(asked = asked + 1)
        val next = (stage + 1..path.journeys.lastIndex).firstOrNull { canAsk(content.at(it)) }
        return if (next == null) copy(stage = stage + 1, asked = 0, done = true) else copy(stage = next, asked = 0)
    }

    /** The journey to start at: the first one that was not shown to be known. One that cannot be checked counts as not known. */
    fun start(content: Content): String {
        val passed = (0 until stage).lastOrNull { canAsk(content.at(it)) } ?: -1
        return path.journeys[(passed + 1).coerceAtMost(path.journeys.lastIndex)]
    }

    companion object {
        const val PER_STAGE = 2

        /** Steps that show knowing something without having just been taught it. The others need a recording, a finger or a lesson first. */
        private val PROBES = listOf(StepKind.FIND, StepKind.RECALL, StepKind.READ, StepKind.SENTENCE, StepKind.SUM, StepKind.MISSING, StepKind.GAP)

        private fun kinds(j: Journey, item: LearningItem) =
            if (StepKind.SOUND in j.steps || item.story != null) emptyList() else QuestionFactory.lessonSteps(j, item).filter { it in PROBES }

        /** Some subjects have no order to be placed in. */
        fun canCheck(content: Content, path: LearningPath) = canAsk(path.journeys.firstOrNull()?.let(content::journey))

        fun canAsk(j: Journey?): Boolean = j != null && j.items.drop(j.items.size / 2).let { l -> l.size >= PER_STAGE && l.all { kinds(j, it).isNotEmpty() } }
    }
}

/** Picks the one thing to do next, so a child never has to choose from a menu. Simple rules, so an adult can be told why. */
object NextUp {
    data class Pick(val journey: Journey, val item: LearningItem, val revision: Boolean, /** For the child's card and the dashboard. */ val why: String = "")

    /** Not going well: no clean lesson since the last mistake, and several mistakes or hints so far. */
    fun isHard(r: ItemRecord): Boolean = r.level <= Mastery.PRACTISING && r.streak == 0 && r.attempts - r.correct + r.hintsUsed >= 3

    fun pick(content: Content, records: Map<String, ItemRecord>, now: Long, starts: Map<String, String> = emptyMap(), /** The lessons of the child's plan. New things come from here first, and then from everywhere. */ plan: Set<String> = emptySet()): Pick? {
        val places = content.journeys.flatMap { j -> j.items.map { it.id to (j to it) } }.toMap()
        // 1. Something ready to be remembered again. When it keeps going wrong, first something it is built from.
        records.values.filter { it.dueMs in 1..now && it.itemId in places }.minByOrNull { it.dueMs }?.let { r ->
            val (j, item) = places.getValue(r.itemId)
            if (isHard(r)) helper(content, records, j, item, r.lastSeenMs)?.let { (hj, hi) ->
                return Pick(hj, hi, false, "${item.name} is tricky. This will help.")
            }
            return Pick(j, item, true, if (isHard(r)) "Let's try this one again together." else "Time to remember this one.")
        }
        // 2. Something new. The path used last goes on, until it is the next one's turn.
        val seen = records.values.filter { it.itemId in places }.sortedByDescending { it.lastSeenMs }.map { places.getValue(it.itemId).first }
        val paths = content.paths.ifEmpty { listOf(LearningPath("all", "", "", content.journeys.map { it.id })) }
        val last = seen.firstOrNull()?.let { j -> paths.firstOrNull { j.id in it.journeys } }
        val swap = last != null && seen.size >= last.turn && seen.take(last.turn).all { it.id in last.journeys }
        // In a circle, so a third path is not forgotten.
        val after = paths.indexOf(last).let { n -> paths.drop(n + 1) + paths.take(n.coerceAtLeast(0)) }
        val order = if (last == null) paths else if (swap) after + last else listOf(last) + after
        for (only in if (plan.isEmpty()) listOf(null) else listOf(plan, null)) for (p in order) {
            val from = p.journeys.indexOf(starts[p.id]).coerceAtLeast(0)
            // What the check showed to be known comes last, not never.
            val ids = p.journeys.drop(from) + p.journeys.take(from)
            val current = seen.firstOrNull { it.id in ids.take(p.journeys.size - from) }?.id
            for (id in (listOfNotNull(current) + ids).filter { only == null || it in only }) {
                val j = content.journey(id) ?: continue
                j.items.firstOrNull { it.id !in records }?.let { i ->
                    val why = if (swap && p != last) "Let's do some ${p.title.lowercase()} now." else if (seen.isEmpty() && p.id in starts) "Your starting place." else if (only != null) "From your plan." else "Something new."
                    return Pick(j, i, false, why)
                }
            }
        }
        // 3. Everything has been met: practise the weakest.
        return places.values.minByOrNull { (_, i) -> records[i.id]?.level?.ordinal ?: -1 }?.let { Pick(it.first, it.second, false, "Let's make this one stronger.") }
    }

    /**
     * The weakest thing [item] is built from: the letter sounds of a word, the words of a sentence, the easier group of sums.
     * Nothing when one of them was practised after [since], the last try of [item].
     */
    private fun helper(content: Content, records: Map<String, ItemRecord>, journey: Journey, item: LearningItem, since: Long): Pair<Journey, LearningItem>? {
        fun parts(ok: (LearningItem) -> Boolean) = content.journeys.flatMap { j -> j.items.filter(ok).map { j to it } }
        val from = when {
            item.blend.isNotEmpty() -> parts { it.sound.isNotEmpty() && it.symbol in item.symbol.map(Char::toString) }
            item.isText -> parts { (it.blend.isNotEmpty() || it.gap != null) && it.symbol in item.words }
            item.sums != null || item.idea != null -> {
                val n = journey.items.indexOf(item)
                if (n > 0) listOf(journey to journey.items[n - 1])
                else content.paths.firstOrNull { journey.id in it.journeys }?.let { p -> p.journeys.getOrNull(p.journeys.indexOf(journey.id) - 1) }
                    ?.let(content::journey)?.let { j -> j.items.map { j to it } }.orEmpty()
            }
            else -> emptyList()
        }
        // One easier thing, then back to the hard one.
        if (from.any { (_, i) -> (records[i.id]?.lastSeenMs ?: 0L) > since }) return null
        return from.filter { (_, i) -> records[i.id].let { r -> r == null || r.level < Mastery.MASTERED } }
            .minByOrNull { (_, i) -> records[i.id]?.level?.ordinal ?: -1 }
    }
}
