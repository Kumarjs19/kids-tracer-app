package com.example.kidstracer.features.learning

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

/** How one skill went in the last "Show what you know": [right] of [asked], all on questions the lessons never showed. */
data class Evidence(val right: Int, val asked: Int, val atMs: Long)

/** One question of a check-up. [itemId] is what to practise again when it goes wrong. */
data class CheckQuestion(val skill: Skill, val itemId: String, val question: Question)

/**
 * "Show what you know": a few questions about things the child has practised, but with words, sentences, sums and pictures they have
 * not met in a lesson. Doing a lesson again can be memory; doing it with something new is understanding.
 */
object CheckUp {
    const val MAX = 8
    private const val PER_SKILL = 3
    private const val MIN = 3
    private const val GAP_MS = 7 * MasteryTracker.DAY_MS

    /** Steps with a new question every time. */
    private val FRESH = listOf(StepKind.SUM, StepKind.MISSING, StepKind.PROBLEM, StepKind.COMPARE)

    /** Sentences made of taught words that no lesson has. A place keeps the "in" or "on" it already has somewhere, so each one makes sense. */
    fun newSentences(content: Content): List<LearningItem> {
        val old = content.journeys.flatMap { it.items }.mapNotNull { it.sentence }
        val whos = old.map { it.who to it.whoEmoji }.distinct().filter { it.first in content.newWho }
        val places = old.map { Triple(it.link, it.where, it.whereEmoji) }.distinct().filter { it.second in content.newWhere }
        return whos.flatMap { (who, emoji) -> places.map { (link, where, whereEmoji) -> Sentence(who, emoji, link, where, whereEmoji) } }
            .filter { s -> s.who != s.where && old.none { it.who == s.who && it.where == s.where } }
            .map { LearningItem("new:${it.who}-${it.link}-${it.where}", "The ${it.who} is ${it.link} the ${it.where}.", "", it.whoEmoji + it.whereEmoji, emptyList(), 0, sentence = it) }
    }

    /** The questions of one check-up. The same [seed] gives the same ones. Empty when too little has been practised. */
    fun questions(content: Content, records: Map<String, ItemRecord>, seed: Long): List<CheckQuestion> {
        val rnd = Random(seed)
        fun known(i: LearningItem) = (records[i.id]?.level ?: Mastery.INTRODUCED) >= Mastery.DEVELOPING
        val all = mutableListOf<CheckQuestion>()
        fun add(kind: StepKind, item: LearningItem, pool: List<LearningItem>, from: LearningItem) {
            val q = QuestionFactory.forStep(kind, item, pool, Random(rnd.nextLong()), rnd.nextLong()) ?: return
            Skill.of(kind, item, false)?.let { all += CheckQuestion(it, from.id, q) }
        }
        for (i in content.journeys.flatMap { it.items }.filter(::known)) i.sorting?.let { s ->
            for (k in SortingQuestions.steps) SortingQuestions.ask(k, s, Random(rnd.nextLong()), rnd.nextLong(), fresh = true)?.let { all += CheckQuestion(Skill.SORTING, i.id, it) }
        }
        for (j in content.journeys) {
            val practised = j.items.filter(::known).shuffled(rnd)
            // One known word or sentence could be known by heart, so reading new ones waits for a few.
            if (practised.size >= MIN && practised[0].blend.isNotEmpty())
                content.newWords.shuffled(rnd).take(PER_SKILL).forEachIndexed { n, w -> add(StepKind.READ, w, j.items + content.newWords, practised[n]) }
            if (practised.size >= MIN && practised[0].sentence != null)
                newSentences(content).shuffled(rnd).take(PER_SKILL).forEachIndexed { n, s -> add(StepKind.SENTENCE, s, j.items, practised[n]) }
            for (i in practised) for (k in QuestionFactory.lessonSteps(j, i)) if (k in FRESH) add(k, i, j.items, i)
        }
        val picked = all.shuffled(rnd).distinctBy { it.question.prompt + it.question.stimulus }.groupBy { it.skill }.values.flatMap { it.take(PER_SKILL) }
        // One of each skill first, then more of each while there is room.
        return if (picked.size < MIN) emptyList() else picked.withIndex().sortedBy { (n, q) -> picked.take(n).count { it.skill == q.skill } }.map { it.value }.take(MAX)
    }

    /** Offered once a week, when there is enough to ask. */
    fun ready(content: Content, records: Map<String, ItemRecord>, last: Long, now: Long): Boolean =
        (last == 0L || now - last >= GAP_MS || now < last) && questions(content, records, 1L).isNotEmpty()
}

/** Keeps the last results of each skill, for each child, so a parent can see change. */
class CheckUpBook(private val store: KeyValueStore, private val now: () -> Long = { System.currentTimeMillis() }) {
    /** The newest result of each skill. */
    fun all(learner: String): Map<Skill, Evidence> = history(learner).mapValues { it.value.last() }

    /** Oldest first, at most [KEPT] for each skill. */
    fun history(learner: String): Map<Skill, List<Evidence>> {
        val o = runCatching { JSONObject(store.getString(key(learner)) ?: return emptyMap()) }.getOrNull() ?: return emptyMap()
        return Skill.values().mapNotNull { s ->
            runCatching { o.optJSONArray(s.name)?.let { l -> s to (0 until l.length()).map { l.getJSONArray(it) }.map { a -> Evidence(a.getInt(0), a.getInt(1), a.getLong(2)) } } }.getOrNull()
        }.filter { it.second.isNotEmpty() }.toMap()
    }

    fun last(learner: String): Long = all(learner).values.maxOfOrNull { it.atMs } ?: 0L

    /** Saves the results in one go. What went wrong is ready to practise at once, but no level goes down because of one new question. */
    fun finish(learner: String, asked: List<CheckQuestion>, right: List<Boolean>) = store.together { s ->
        val results = asked.zip(right)
        val old = history(learner)
        val merged = old + results.groupBy { it.first.skill }.mapValues { (skill, l) -> (old[skill].orEmpty() + Evidence(l.count { it.second }, l.size, now())).takeLast(KEPT) }
        s.putString(key(learner), JSONObject().also { o -> merged.forEach { (k, l) -> o.put(k.name, JSONArray(l.map { e -> JSONArray(listOf(e.right, e.asked, e.atMs)) })) } }.toString())
        MasteryTracker(s, now).practiseNow(learner, results.filter { !it.second }.map { it.first.itemId }.toSet())
    }

    fun forget(learner: String) = store.remove(key(learner))

    private fun key(learner: String) = "checkup_v1_$learner"

    companion object { const val KEPT = 8 }
}
