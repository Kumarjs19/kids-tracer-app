package com.example.kidstracer.features.learning

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject
import java.util.TimeZone
import kotlin.random.Random

/** One sentence to build. The first word has the capital letter and the last one the full stop, as in a book. */
data class SentenceTask(val text: String, /** The words mixed up, never already in order. */ val tiles: List<String>) {
    val words: List<String> get() = text.split(' ')

    /** How many words from the start are right. [picked] are places in [tiles]. */
    fun rightSoFar(picked: List<Int>): Int = picked.map { tiles[it] }.zip(words).takeWhile { (a, b) -> a == b }.size

    /** What helps with the first word that is wrong, or null when the sentence is right. Two tiles with the same word are as good as each other. */
    fun hint(picked: List<Int>): String? {
        val right = rightSoFar(picked)
        return when {
            right == words.size -> null
            right == 0 -> "Which word has a big letter? It comes first."
            tiles[picked.last()].last() != '.' -> "Which word has a full stop? It comes last."
            else -> "The first ${if (right == 1) "word is" else "$right words are"} right. Look at the picture. What comes next?"
        }
    }
}

/** When a sentence comes back: on [day], after it was built alone [times] times in a row. */
data class Comeback(val day: Int, val times: Int)

/** Where a child is. [level] is 0 before the first round. [built] has every sentence that was met, true when it was built alone at the first try. */
data class SentencePlace(val level: Int = 0, val built: Map<String, Boolean> = emptyMap(), val back: Map<String, Comeback> = emptyMap()) {
    val alone: Int get() = built.values.count { it }

    /** Sentences that are due again on [today]: hard ones first, then the longest wait. One from before the app kept days is due at once. */
    fun due(today: Int): List<String> = built.keys.filter { dayOf(it) <= today }.sortedWith(compareBy({ built[it] == true }, { dayOf(it) }))
    fun dayOf(sentence: String): Int = back[sentence]?.day ?: 0
}

/** "Build a sentence": word tiles become the sentence that fits a picture. Four levels, from four words to eight. */
class SentenceBuilder(val levels: List<List<String>>, val review: ContentReview) {
    fun levelOf(place: SentencePlace): Int = place.level.coerceIn(1, levels.size)

    /**
     * At most two sentences that are due again, from any level, then new ones of the child's level. When those run out, more that are
     * due, then those that are due soonest. One that was hard a moment ago comes last: it would test the memory of the last minute.
     */
    fun tasks(place: SentencePlace, seed: Long, today: Int): List<SentenceTask> {
        val rnd = Random(seed); val all = levels.flatten().toSet()
        val due = place.due(today).filter { it in all }; val level = levels[levelOf(place) - 1].shuffled(rnd)
        val rest = level.filter { it in place.built }.sortedWith(compareBy({ place.built[it] == false }, { place.dayOf(it) }))
        return (due.take(AGAIN) + level.filter { it !in place.built } + due + rest).distinct().take(ROUND).map { s ->
            val words = s.split(' ')
            SentenceTask(s, generateSequence { words.shuffled(rnd) }.first { it != words && it[0] != words[0] })
        }
    }

    /** Up after a round with at most one slip, down after a round with at most one right. One slip is too many to go up when most of the round was easier. */
    fun after(place: SentencePlace, tasks: List<SentenceTask>, alone: List<Boolean>, today: Int): SentencePlace {
        val right = alone.count { it }; val level = levelOf(place); val own = tasks.count { it.text in levels[level - 1] }
        val to = if (right == tasks.size || (right == tasks.size - 1 && own * 2 > tasks.size)) level + 1 else if (right <= 1) level - 1 else level
        val done = tasks.map { it.text }.zip(alone)
        val back = done.associate { (s, ok) ->
            val before = place.back[s]
            // Built again before its day: that shows little, so the wait does not grow.
            val times = if (!ok) 0 else if (before != null && today < before.day) before.times else (before?.times ?: 0) + 1
            s to Comeback(today + if (times == 0) 1 else WAIT[(times - 1).coerceAtMost(WAIT.lastIndex)], times)
        }
        return SentencePlace(to.coerceIn(1, levels.size), place.built + done, place.back + back)
    }

    /** Content defects, run by a unit test. [taught] is every word that a lesson teaches a child to read. */
    fun problems(taught: Set<String>): List<String> = buildList {
        if (levels.flatten().toSet().size != levels.flatten().size) add("a sentence is there twice")
        levels.forEachIndexed { n, l ->
            if (l.size < ROUND * 2) add("level ${n + 1} needs sentences for two rounds")
            for (s in l) {
                if (!s[0].isUpperCase() || s.last() != '.' || s.dropLast(1).any { !it.isLetter() && it != ' ' } || s.drop(1).any { it.isUpperCase() }) add("\"$s\" needs one capital, one full stop and nothing else")
                // "The cat and the dog" is as right as "the dog and the cat".
                if (" and " in s) add("\"$s\" has more than one right order")
                s.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() && it !in taught }.forEach { add("\"$s\": \"$it\" has not been taught") }
            }
        }
        if (levels.map { l -> l.sumOf { it.split(' ').size } * 100 / l.size }.zipWithNext().any { (a, b) -> a >= b }) add("each level needs longer sentences")
    }

    companion object {
        /** The day by the clock on the wall, so that "tomorrow" starts at midnight. */
        fun today(ms: Long = System.currentTimeMillis()): Int = ((ms + TimeZone.getDefault().getOffset(ms)) / MasteryTracker.DAY_MS).toInt()

        const val ROUND = 4

        /** How many sentences of a round may come back from an earlier day while there are new ones. */
        const val AGAIN = 2

        /** Days until a sentence comes back, longer each time it was built alone. */
        private val WAIT = listOf(3, 7, 21, 60)

        fun parse(json: String): SentenceBuilder {
            val root = JSONObject(json); val a = root.getJSONArray("levels")
            return SentenceBuilder((0 until a.length()).map { a.getJSONArray(it) }.map { l -> (0 until l.length()).map { l.getString(it) } }, ContentReview.valueOf(root.optString("review", "DRAFT")))
        }
    }
}

/** Keeps each child's place. */
class SentenceBook(private val store: KeyValueStore) {
    fun of(learner: String): SentencePlace = runCatching {
        val o = JSONObject(store.getString(key(learner)) ?: return SentencePlace()); val b = o.getJSONObject("built")
        val d = o.optJSONObject("back") ?: JSONObject()
        SentencePlace(o.getInt("level"), b.keys().asSequence().associateWith { b.getBoolean(it) }, d.keys().asSequence().associateWith { s -> d.getJSONArray(s).let { Comeback(it.getInt(0), it.getInt(1)) } })
    }.getOrDefault(SentencePlace())

    fun save(learner: String, p: SentencePlace) = store.putString(key(learner), JSONObject().put("level", p.level).put("built", JSONObject().also { o -> p.built.forEach { (k, v) -> o.put(k, v) } })
        .put("back", JSONObject().also { o -> p.back.forEach { (k, v) -> o.put(k, JSONArray(listOf(v.day, v.times))) } }).toString())

    fun forget(learner: String) = store.remove(key(learner))

    private fun key(learner: String) = "sentences_v1_$learner"
}
