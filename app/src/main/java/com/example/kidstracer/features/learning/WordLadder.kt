package com.example.kidstracer.features.learning

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

/** A word to read alone. [parts] are its sounds (ch-i-ck) or its two halves (rab-bit). Only one part means that it is read as a whole. */
data class LadderWord(val parts: List<String>, val emoji: String, val halves: Boolean) {
    val word: String get() = parts.joinToString("")
}

/** [hint] tells the child how words of this level work. */
data class LadderLevel(val title: String, val hint: String, val words: List<LadderWord>)

/** How hard the words may be. The child or a grown-up chooses, and inside it the app still goes up and down. */
enum class Reach(val label: String, val levels: IntRange) { FIT("Just right", 1..6), EASY("Easy", 1..2), MEDIUM("Medium", 3..4), HARD("Hard", 5..6) }

/** The last time a word was asked. [alone] is true when the first pick was right and no hint was used. */
data class WordMark(val alone: Boolean, val atMs: Long)

/** [level] is 0 before the first round. [hard] is true after one round that was too hard. */
data class LadderPlace(val level: Int = 0, val hard: Boolean = false, val reach: Reach = Reach.FIT, val words: Map<String, WordMark> = emptyMap()) {
    val alone: Int get() = words.values.count { it.alone }
    /** Words to come back to, the oldest first. */
    val again: List<String> get() = words.filterValues { !it.alone }.toList().sortedBy { it.second.atMs }.map { it.first }
}

data class LadderTask(val word: LadderWord, val question: Question)

/**
 * "New words": a store of words on six levels, so that a child does not read the same few words again and again. A round takes words that
 * were never asked. Only a word that went wrong comes back, one in each round. After a good round the words get harder, after two hard ones easier.
 */
class WordLadder(val levels: List<LadderLevel>, val review: ContentReview) {
    fun levelOf(place: LadderPlace, start: Int = 1): Int = (if (place.level == 0) start else place.level).coerceIn(place.reach.levels)

    private fun fresh(level: Int, place: LadderPlace) = levels[level - 1].words.filter { it.word !in place.words }

    /** The words of the next round. All different, and new ones as long as there are any. */
    fun round(place: LadderPlace, seed: Long, start: Int = 1): List<LadderWord> {
        val rnd = Random(seed); val here = levelOf(place, start); val all = levels.flatMap { it.words }.associateBy { it.word }
        // Too hard for now: a word from a level above waits until the child is there again.
        val near = place.reach.levels.filter { it <= here }.flatMap { l -> levels[l - 1].words }.map { it.word }.toSet()
        val back = place.again.filter { it in near }.mapNotNull(all::get).take(1)
        val new = fresh(here, place).shuffled(rnd).take(ROUND - back.size)
        // Then new words from the nearest other level, easier ones first. Known words come back only when nothing new is left.
        val others = place.reach.levels.filter { it != here }.sortedBy { if (it < here) here - it else 100 + it }.flatMap { fresh(it, place).shuffled(rnd) }
        val old = levels[here - 1].words.filter { it.word in place.words && it !in back }.sortedWith(compareBy({ place.words.getValue(it.word).alone }, { place.words.getValue(it.word).atMs }))
        val rest = (others + old).take(ROUND - back.size - new.size)
        return new + rest + back
    }

    /** Three ways to ask, one after the other: read and find the picture, find the word for a picture, and put in the missing part. */
    fun tasks(place: LadderPlace, seed: Long, start: Int = 1): List<LadderTask> = round(place, seed, start).mapIndexed { n, w ->
        val rnd = Random(seed * 31 + n); val level = levels.first { w in it.words }
        LadderTask(w, when (if (n % 3 == 2 && w.parts.size == 1) 1 else n % 3) { 0 -> read(w, level, rnd); 1 -> find(w, level, rnd); else -> fill(w, level, rnd) })
    }

    private fun hint(w: LadderWord, level: LadderLevel) = if (w.parts.size > 1) "${level.hint} ${cut(w)}" else level.hint
    private fun cut(w: LadderWord) = w.parts.joinToString(" · ")
    private fun told(w: LadderWord) = if (w.parts.size > 1) "${cut(w)} makes ${w.word}." else "The word is ${w.word}."

    private fun read(w: LadderWord, level: LadderLevel, rnd: Random): Question {
        val some = (level.words.filter { it != w }.shuffled(rnd).take(3) + w).shuffled(rnd)
        return Question(StepKind.DECODE, "Read the word. Which picture is it?", w.word, some.map { it.emoji }, some.indexOf(w), hint(w, level), "It says ${w.word}. Find the picture for ${w.word}.", told(w), said = some.map { it.word })
    }

    private fun find(w: LadderWord, level: LadderLevel, rnd: Random): Question {
        // Words that look alike, so that the first letter alone is not enough.
        fun like(o: LadderWord) = o.word.toSet().intersect(w.word.toSet()).size * 2 + (if (o.word.first() == w.word.first()) 3 else 0) - kotlin.math.abs(o.word.length - w.word.length)
        val some = (level.words.filter { it != w }.shuffled(rnd).sortedByDescending(::like).take(4).shuffled(rnd).take(2) + w).shuffled(rnd)
        return Question(StepKind.READ, "Which word fits the picture?", w.emoji, some.map { it.word }, some.indexOf(w), hint(w, level).let { if (w.parts.size > 1) level.hint else it }, "Read each word slowly, from the first letter to the last.", told(w))
    }

    private fun fill(w: LadderWord, level: LadderLevel, rnd: Random): Question {
        val gap = w.parts.indices.random(rnd); val right = w.parts[gap]
        fun vowel(s: String) = s.any { it in "aeiou" }
        val others = level.words.flatMap { o -> if (w.halves) listOfNotNull(o.parts.getOrNull(gap)) else o.parts }.distinct().filter { it != right && (w.halves || vowel(it) == vowel(right)) }
        val some = (others.shuffled(rnd).take(2) + right).shuffled(rnd)
        return Question(StepKind.TEAM, "Which part is missing?", "${w.emoji}\n" + w.parts.mapIndexed { i, p -> if (i == gap) "__" else p }.joinToString(""), some, some.indexOf(right),
            "Say what you see in the picture. Say it slowly and listen for the missing part.", "Put each part in the gap and read the word.", told(w), canSay = false)
    }

    /** [alone] says for each word of the round whether the first pick was right without a hint. */
    fun after(place: LadderPlace, round: List<LadderWord>, alone: List<Boolean>, now: Long, start: Int = 1): LadderPlace {
        val here = levelOf(place, start); val good = alone.count { it }
        val seen = place.copy(words = place.words + round.zip(alone) { w, a -> w.word to WordMark(a, now) })
        val low = good * 2 < round.size
        val (to, hard) = when {
            low && place.hard -> here - 1 to false
            low -> here to true
            // Also up when every word of the level was met, so that the words do not start again from the beginning.
            good >= round.size - 1 || fresh(here, seen).isEmpty() -> here + 1 to false
            else -> here to false
        }
        return seen.copy(level = to.coerceIn(place.reach.levels), hard = hard)
    }

    fun problems(taken: Set<String>): List<String> = buildList {
        val all = levels.flatMap { it.words }.map { it.word }
        all.groupBy { it }.filter { it.value.size > 1 }.keys.forEach { add("\"$it\" is used twice") }
        all.filter { it in taken }.forEach { add("\"$it\" is in a lesson or kept for the check-up, so it is not new") }
        if (levels.size != Reach.FIT.levels.last) add("needs ${Reach.FIT.levels.last} levels")
        for (l in levels) {
            if (l.words.size < ROUND * 3) add("${l.title}: needs words for three rounds")
            if (l.words.map { it.emoji }.toSet().size != l.words.size) add("${l.title}: a picture is used twice")
            if (!l.hint.endsWith(".")) add("${l.title}: needs a hint")
        }
    }

    companion object {
        const val ROUND = 6

        /** A child who reads longer words in the lessons does not begin with three letters. */
        fun start(records: Map<String, ItemRecord>): Int {
            fun known(ids: (String) -> Boolean) = records.values.count { ids(it.itemId) && it.level >= Mastery.DEVELOPING }
            return if (known { it.startsWith("team:") } >= 3) 4 else if (known { it in LONGER } >= 3) 3 else if (known { it.startsWith("word:") } >= 6) 2 else 1
        }
        private val LONGER = setOf("word:frog", "word:crab", "word:flag", "word:plug", "word:swim", "word:clap", "word:grin", "word:drum", "word:hand", "word:milk", "word:lamp", "word:tent")

        fun parse(json: String): WordLadder {
            val root = JSONObject(json); val a = root.getJSONArray("levels")
            return WordLadder((0 until a.length()).map { a.getJSONObject(it) }.map { l ->
                val w = l.getJSONArray("words")
                LadderLevel(l.getString("title"), l.getString("hint"), (0 until w.length()).map { w.getJSONArray(it) }.map { LadderWord(it.getString(0).split('-', '|'), it.getString(1), '|' in it.getString(0)) })
            }, ContentReview.valueOf(root.optString("review", "DRAFT")))
        }
    }
}

/** A round that was left in the middle. [answers] has one letter for each word that was asked: a when it was read alone, n when not. */
data class OpenRound(val seed: Long, val start: Int, val answers: String)

/** Keeps each child's words. */
class LadderBook(private val store: KeyValueStore) {
    fun of(learner: String): LadderPlace = runCatching {
        val o = JSONObject(store.getString(key(learner)) ?: return LadderPlace()); val w = o.getJSONObject("words")
        LadderPlace(o.getInt("level"), o.optBoolean("hard"), Reach.valueOf(o.getString("reach")), w.keys().asSequence().associateWith { k -> w.getJSONArray(k).let { WordMark(it.getBoolean(0), it.getLong(1)) } })
    }.getOrDefault(LadderPlace())

    fun save(learner: String, p: LadderPlace) = store.putString(key(learner), JSONObject().put("level", p.level).put("hard", p.hard).put("reach", p.reach.name)
        .put("words", JSONObject().also { o -> p.words.forEach { (k, v) -> o.put(k, JSONArray(listOf(v.alone, v.atMs))) } }).toString())

    fun open(learner: String): OpenRound? = store.getString(openKey(learner))?.split(' ')?.takeIf { it.size == 3 && it[2].isNotEmpty() && it[2].length <= WordLadder.ROUND }?.let { (s, l, a) ->
        OpenRound(s.toLongOrNull() ?: return null, l.toIntOrNull() ?: return null, a)
    }

    fun keepOpen(learner: String, r: OpenRound?) = if (r == null) store.remove(openKey(learner)) else store.putString(openKey(learner), "${r.seed} ${r.start} ${r.answers}")

    fun forget(learner: String) { store.remove(key(learner)); store.remove(openKey(learner)) }

    private fun key(learner: String) = "word_ladder_v1_$learner"
    private fun openKey(learner: String) = "word_ladder_open_v1_$learner"
}
