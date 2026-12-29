package com.example.kidstracer.features.learning

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

/** What a question about a story asks a child to do. [tip] is something a grown-up can say while reading any book together. */
enum class ReadingAsk(val label: String, val tip: String) {
    FIND("Finds what the story says", "Ask \"Where does it say that?\" and let your child put a finger on the line."),
    THINK("Works out what the story does not say", "Ask \"Why do you think so?\" and look together for the line that helps."),
    ORDER("Knows what came first and last", "After a story ask \"What happened first? And then?\""),
    WORD("Knows who \"he\", \"she\" or \"it\" is", "Stop at \"he\", \"she\" or \"it\" and ask \"Who is that?\""),
    PROVE("Shows the line that tells the answer", "After an answer ask \"Which words told you?\" and let your child show you."),
}

/** [line] is the line of the story that holds the answer, or that it can be worked out from. [prove] when only that line does, so that the child can be asked to find it. */
data class ShelfQuestion(val kind: ReadingAsk, val ask: String, val right: String, val wrong: List<String>, val line: Int, val because: String, val prove: Boolean = false) {
    fun options(rnd: Random): List<String> = (wrong + right).shuffled(rnd)
}

/** [order] is three lines that can only have happened one after the other, or nothing when the story does not tell what came first.
 * [show] says each line again in the plain words that the drawings understand: "The dog can see the mug." for "He can see my mug." */
data class ShelfStory(val id: String, val level: Int, val title: String, val lines: List<String>, val questions: List<ShelfQuestion>, val show: List<String> = lines, val order: List<Int> = emptyList()) {
    /** The three lines mixed up, and never already in order. */
    fun mixed(rnd: Random): List<Int> = generateSequence { order.shuffled(rnd) }.first { it != order || order.size < 2 }

    /** Beginning, middle and end, to tell the story again from. */
    val parts: List<Int> get() = order.ifEmpty { listOf(0, lines.size / 2, lines.lastIndex) }
}

/** One answer, by the first pick. */
data class ReadingAnswer(val kind: ReadingAsk, val right: Boolean, val atMs: Long)

/** Where a child is on the shelf. [level] is 0 until the first story. [hard] is true after one story that was too hard. */
data class ShelfPlace(val level: Int = 0, val hard: Boolean = false, val seen: Map<String, Long> = emptyMap(), val answers: List<ReadingAnswer> = emptyList()) {
    /** Right and asked for each kind of question that was met. */
    val kinds: Map<ReadingAsk, Pair<Int, Int>> get() = answers.groupBy { it.kind }.toSortedMap().mapValues { (_, l) -> l.count { it.right } to l.size }

    /** The kind that goes wrong most, once there is enough to tell. */
    val toPractise: ReadingAsk? get() = kinds.filterValues { (right, asked) -> asked >= ENOUGH && right * 10 < asked * 7 }.minByOrNull { (_, v) -> v.first.toDouble() / v.second }?.key

    companion object { const val ENOUGH = 3 }
}

/**
 * "Stories just for me": short stories on five levels. After each one the app chooses the next: harder after a story that was read and
 * understood alone, easier after two that were too hard, and with more of the kind of question that goes wrong. A child never sees a score.
 */
class StoryShelf(val stories: List<ShelfStory>, val review: ContentReview) {
    /** What comes next, or null only when the shelf is empty. A new story first, then the one read longest ago. */
    fun next(place: ShelfPlace, start: Int = 1): ShelfStory? {
        val level = if (place.level == 0) start else place.level
        val here = stories.filter { it.level == level }.ifEmpty { stories }
        val fresh = here.filter { it.id !in place.seen }
        val practise = place.toPractise
        return if (fresh.isEmpty()) here.minByOrNull { place.seen.getValue(it.id) }
        else fresh.maxByOrNull { s -> s.questions.count { it.kind == practise } }
    }

    /** [right] is the first pick of each question, in order. [helped] when the story was read to the child. */
    fun after(place: ShelfPlace, story: ShelfStory, right: List<Boolean>, helped: Boolean, now: Long): ShelfPlace {
        val good = right.count { it }
        val level = story.level
        // Answers can be remembered from the last time, so a story read again within a week shows nothing new.
        val again = !isNew(place, story, now)
        val tooHard = good * 2 < right.size
        val (to, hard) = when {
            tooHard && place.hard && level > LEVELS.first -> level - 1 to false
            tooHard -> level to true
            good == right.size && !helped && !again && level < LEVELS.last -> level + 1 to false
            else -> level to false
        }
        val answers = if (again) emptyList() else story.questions.zip(right) { q, r -> ReadingAnswer(q.kind, r, now) }
        return ShelfPlace(to, hard, place.seen + (story.id to now), (place.answers + answers).takeLast(KEPT))
    }

    /** Putting the story in order is one more answer about what came first. It does not move the level, which is about reading alone. */
    fun ordered(place: ShelfPlace, right: Boolean, now: Long): ShelfPlace = more(place, ReadingAsk.ORDER, right, now)

    /** Finding the line that tells the answer. It does not move the level either. */
    fun proved(place: ShelfPlace, right: Boolean, now: Long): ShelfPlace = more(place, ReadingAsk.PROVE, right, now)

    private fun more(place: ShelfPlace, kind: ReadingAsk, right: Boolean, now: Long) = place.copy(answers = (place.answers + ReadingAnswer(kind, right, now)).takeLast(KEPT))

    /** Whether answers about this story show something new, because it was not read within a week. */
    fun isNew(place: ShelfPlace, story: ShelfStory, now: Long): Boolean = place.seen[story.id]?.let { now - it >= REMEMBERED_MS } ?: true

    /** Content defects, run by a unit test. [taught] is every word that a lesson teaches a child to read. */
    fun problems(taught: Set<String>, teams: Set<String>): List<String> = buildList {
        fun words(s: String) = s.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        if (stories.map { it.id }.toSet().size != stories.size || stories.map { it.lines }.toSet().size != stories.size) add("two stories are the same")
        for (n in LEVELS) stories.filter { it.level == n }.let { l ->
            if (l.size < 4) add("level $n needs four stories")
            if (l.flatMap { s -> s.questions.map { it.kind } }.toSet().size < 3) add("level $n needs three kinds of questions")
        }
        for (s in stories) {
            val known = if (s.level == LEVELS.last) taught + teams else taught
            if (s.level !in LEVELS || s.lines.size < 3 || s.questions.size != ASKED) add("${s.id}: needs a level, three lines and $ASKED questions")
            if (s.lines.any { it.last() !in ".!" || !it.first().isUpperCase() }) add("${s.id}: a line needs a capital and a full stop")
            if (s.order.isNotEmpty() && (s.order.size != 3 || s.order != s.order.distinct().sorted() || s.order.any { it !in s.lines.indices } || s.order.map { s.lines[it] }.toSet().size != 3)) add("${s.id}: needs three different lines to put in order")
            if (s.questions.count { it.prove } != 1) add("${s.id}: needs one question whose line the child finds")
            if (s.questions.any { q -> q.prove && s.lines.count { it == s.lines.getOrNull(q.line) } != 1 }) add("${s.id}: the line to find is there twice")
            if (s.show.size != s.lines.size) add("${s.id}: every line needs its picture")
            if (s.questions.none { it.kind != ReadingAsk.FIND }) add("${s.id}: needs a question to think about")
            for (q in s.questions) {
                if (!q.ask.endsWith("?") || !q.because.endsWith(".")) add("${s.id}: \"${q.ask}\" needs a question mark and a reason")
                if (q.wrong.size != 2 || (q.wrong + q.right).toSet().size != 3) add("${s.id}: \"${q.ask}\" needs three different answers")
                if (q.line !in s.lines.indices) add("${s.id}: \"${q.ask}\" points to no line")
                if (q.kind == ReadingAsk.FIND && !words(s.lines[q.line]).containsAll(words(q.right) - setOf("a", "the"))) add("${s.id}: line ${q.line} does not say \"${q.right}\"")
            }
            (s.lines + s.questions.flatMap { it.wrong + it.right }).flatMap(::words).filter { it !in known }.toSet().forEach { add("${s.id}: \"$it\" has not been taught") }
        }
    }

    companion object {
        val LEVELS = 1..5
        const val ASKED = 3
        const val KEPT = 45
        const val REMEMBERED_MS = 7 * MasteryTracker.DAY_MS
        /** Hearing a word or two is fine. More than that, and the story was not read alone. */
        const val WORDS_HEARD = 2

        /** What a level is about, for a parent. */
        val ABOUT = listOf("three short lines", "a small surprise in the story", "he, she and it", "longer stories to think about", "words with letter pairs, such as sh and oa")

        /** Where to begin: a child who can already find things out from a text does not start with three short lines. */
        fun start(records: Map<String, ItemRecord>): Int {
            fun known(prefix: String) = records.values.count { it.itemId.startsWith(prefix) && it.level >= Mastery.DEVELOPING }
            return if (known("find:") >= 2) 3 else if (known("truth:") >= 2 || known("story:") >= 6) 2 else 1
        }

        fun parse(json: String): StoryShelf {
            val root = JSONObject(json)
            fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
            fun JSONArray.strings() = (0 until length()).map { getString(it) }
            return StoryShelf(root.getJSONArray("passages").objects().map { o ->
                ShelfStory(o.getString("id"), o.getInt("level"), o.getString("title"), o.getJSONArray("lines").strings(), o.getJSONArray("questions").objects().map { q ->
                    ShelfQuestion(ReadingAsk.valueOf(q.getString("kind")), q.getString("ask"), q.getString("right"), q.getJSONArray("wrong").strings(), q.getInt("line"), q.getString("because"), q.optBoolean("prove"))
                }, o.optJSONArray("show")?.strings() ?: o.getJSONArray("lines").strings(), o.optJSONArray("order")?.let { a -> (0 until a.length()).map(a::getInt) } ?: emptyList())
            }, ContentReview.valueOf(root.optString("review", "DRAFT")))
        }
    }
}

/** Splits a line into the groups of words that belong together when it is read aloud: "My cat | can nap | in the sun." */
object Phrases {
    private val DOING = setOf("is", "has", "can", "see", "hop")
    private val PLACE = setOf("in", "on")

    fun of(line: String): List<String> = line.split(Regex("(?<=[.!]) +|(?<=,) +(?=and )")).flatMap { part ->
        val words = part.split(' '); val said = words.map { it.lowercase().trim('.', '!', ',') }
        // Who it is about, when that takes two words or more. "He can" and "It is" stay together.
        val who = said.indexOfFirst { it in DOING }.takeIf { it >= 2 && said[0] != "and" } ?: 0
        (if (who > 0) listOf(words.take(who)) else emptyList()) + tail(words.drop(who), said.drop(who))
    }.map { it.joinToString(" ") }

    private fun tail(words: List<String>, said: List<String>): List<List<String>> {
        if (words.size < 5) return listOf(words)
        val cut = (2 until said.size).firstOrNull { i -> (said[i] in PLACE && said.size - i >= 3 || said[i] == "and") && said[i - 1] != "not" && !(i == 2 && said[1] == "is") } ?: return listOf(words)
        return listOf(words.take(cut), words.drop(cut))
    }
}

/** Keeps each child's place on the shelf. */
class ShelfBook(private val store: KeyValueStore) {
    fun of(learner: String): ShelfPlace = runCatching {
        val o = JSONObject(store.getString(key(learner)) ?: return ShelfPlace())
        val seen = o.getJSONObject("seen"); val answers = o.getJSONArray("answers")
        ShelfPlace(o.getInt("level").coerceIn(StoryShelf.LEVELS), o.optBoolean("hard"), seen.keys().asSequence().associateWith { seen.getLong(it) },
            (0 until answers.length()).map { answers.getJSONArray(it) }.map { ReadingAnswer(ReadingAsk.valueOf(it.getString(0)), it.getBoolean(1), it.getLong(2)) })
    }.getOrDefault(ShelfPlace())

    fun save(learner: String, p: ShelfPlace) = store.putString(key(learner), JSONObject().put("level", p.level).put("hard", p.hard)
        .put("seen", JSONObject().also { o -> p.seen.forEach { (k, v) -> o.put(k, v) } })
        .put("answers", JSONArray(p.answers.map { JSONArray(listOf(it.kind.name, it.right, it.atMs)) })).toString())

    fun forget(learner: String) = store.remove(key(learner))

    private fun key(learner: String) = "story_shelf_v1_$learner"
}
