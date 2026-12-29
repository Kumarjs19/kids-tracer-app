package com.example.kidstracer.features.learning

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

enum class KnKind { LETTER, SIGN, WORD, NUMBER, /** A day or a month: a word that no picture can show. */ NAME }

/**
 * One thing to learn in Kannada, always together with a word and a picture. [roman] writes long vowels double (aa, ii, uu, ee, oo).
 * [inside] is true when the letter is in the word but not at its start; [count] is for numbers.
 */
data class KnItem(
    val id: String, val kind: KnKind, val symbol: String, val say: String, val word: String, val roman: String, val english: String, val emoji: String,
    val sign: String = "", val inside: Boolean = false, val count: Int = 0,
    /** Says which day or month is meant, without its name. */
    val clue: String = "",
) {
    /** The clue for two voices: the English words, then the Kannada word. */
    val clueSaid: Pair<String, String> get() = clue.indexOfFirst { it in '\u0C80'..'\u0CFF' }.let { if (it < 0) clue to "" else clue.take(it).trim() to clue.drop(it).takeWhile { c -> c in '\u0C80'..'\u0CFF' } }
    /** Learned as a whole word, so it is not written over. */
    val whole: Boolean get() = kind == KnKind.WORD || kind == KnKind.NAME

    /** A letter that few words use is learned without a word. */
    val rare: Boolean get() = kind == KnKind.LETTER && word == symbol

    /** The word with the letter that is asked for left out, together with every sign on it. */
    val gap: String get() {
        val at = if (inside) word.indexOf(symbol) else 0
        var end = at + symbol.length
        while (end < word.length && word[end] in SIGNS) end++
        return word.substring(0, at) + "＿" + word.substring(end)
    }

    companion object {
        /** Vowel signs, the ring after a vowel, and the sign that takes the vowel away. */
        const val SIGNS = "ಾಿೀುೂೃೆೇೈೊೋೌ್ಂಃ"
    }
}

data class KnSet(val id: String, val title: String, val english: String, val items: List<KnItem>)

enum class KnStep { MEET, WRITE, LISTEN, PICTURE }

data class KnPage(val step: KnStep, val item: KnItem, val options: List<String> = emptyList()) {
    /** What a tap must match. A word is read, so its answers are pictures; the others are answered with writing. */
    val right: String get() = if (step == KnStep.PICTURE && item.kind == KnKind.WORD) item.emoji else item.symbol
}

/** What a child has shown of one item. [box] counts the days on which it was known at the first try. */
data class KnMark(val box: Int = 0, val dueMs: Long = 0L, val missed: Int = 0) {
    val known get() = box >= Kannada.KNOWN
}

/** The Kannada lessons: aksharamale, first words, vowel signs and numbers. */
class Kannada(val sets: List<KnSet>, val review: ContentReview) {
    val items = sets.flatMap { it.items }

    /** The first set that is not finished, or null when every item has been met. */
    fun next(marks: Map<String, KnMark>): KnSet? = sets.firstOrNull { s -> s.items.any { it.id !in marks } }

    /** Known things whose day has come and hard things, the hardest first. */
    fun due(marks: Map<String, KnMark>, now: Long): List<KnItem> =
        items.filter { i -> marks[i.id]?.let { it.dueMs <= now } == true }.sortedWith(compareBy({ marks.getValue(it.id).box }, { -marks.getValue(it.id).missed }))

    /** Meet each new thing, write it, then find it; [again] mixes in things from earlier lessons. */
    fun lesson(set: KnSet, again: List<KnItem>, random: Random): List<KnPage> {
        val new = set.items.flatMap { i -> listOf(KnPage(KnStep.MEET, i)) + if (i.whole) emptyList() else listOf(KnPage(KnStep.WRITE, i)) }
        return new + questions(set.items + again.filter { it !in set.items }.take(AGAIN), random)
    }

    fun practice(due: List<KnItem>, random: Random): List<KnPage> = questions(due.take(PRACTICE), random)

    /** Everything is asked by ear first and later with its picture, so that no two questions about one thing follow each other. */
    private fun questions(l: List<KnItem>, random: Random): List<KnPage> {
        val first = l.shuffled(random)
        return listOf(KnStep.LISTEN, KnStep.PICTURE).flatMap { step -> first.map { KnPage(step, it, options(step, it, random)) } }
    }

    private fun options(step: KnStep, item: KnItem, random: Random): List<String> {
        val pictures = step == KnStep.PICTURE && item.kind == KnKind.WORD
        val here = sets.indexOfFirst { item in it.items }
        // Only things that were met by then, the same set first.
        val met = (sets[here].items + sets.take(here).asReversed().flatMap { it.items }).filter { it.kind == item.kind && it.id != item.id }
        val near = LOOK_ALIKE.firstOrNull { item.symbol in it }.orEmpty()
        val wrong = when (item.kind) {
            KnKind.SIGN -> {
                // The same letter with other signs that were taught by then, first the short or long partner: this is what a child mixes up.
                val taught = met.map { it.sign }.distinct()
                val base = item.symbol.removeSuffix(item.sign)
                (PARTNERS.firstOrNull { item.sign in it }.orEmpty().filter { it in taught } + taught).filter { it != item.sign }.map { base + it }
            }
            KnKind.WORD -> met.shuffled(random).sortedBy { if (it in sets[here].items) 0 else 1 }.map { if (pictures) it.emoji else it.symbol }
            else -> met.shuffled(random).sortedBy { if (it.symbol in near) 0 else if (it in sets[here].items) 1 else 2 }.map { it.symbol }
        }
        val right = if (pictures) item.emoji else item.symbol
        // Never a wrong answer that is in the word as well.
        return (listOf(right) + wrong.filter { it != right && (pictures || item.kind == KnKind.NUMBER || step == KnStep.LISTEN || it !in item.word) }.distinct().take(2)).shuffled(random)
    }

    /** What is wrong with the content, in words. Empty when it can be used. */
    fun problems(): List<String> = buildList {
        items.groupBy { it.id }.filter { it.value.size > 1 }.keys.forEach { add("$it is there twice") }
        sets.forEach { s ->
            if (s.items.map { it.emoji }.distinct().size != s.items.size && s.items.none { it.kind == KnKind.NUMBER || it.kind == KnKind.NAME || it.rare }) add("${s.id}: two things share a picture")
            s.items.forEach { i ->
                fun bad(why: String) = add("${i.id}: $why")
                if (listOf(i.symbol, i.word, i.say).any { t -> t.isBlank() || t.any { it !in '\u0C80'..'\u0CFF' } }) bad("not Kannada")
                if (i.roman.isBlank() || i.english.isBlank() || i.emoji.isBlank()) bad("something is missing")
                when (i.kind) {
                    KnKind.LETTER -> if (i.inside && i.symbol !in i.word || !i.inside && !i.word.startsWith(i.symbol)) bad("the word does not have it there")
                    KnKind.SIGN -> if (!i.symbol.endsWith(i.sign) || i.sign.length != 1 || i.symbol !in i.word || i.inside == i.word.startsWith(i.symbol)) bad("the word does not have it there")
                    KnKind.WORD -> if (i.symbol != i.word) bad("the word is written in two ways")
                    KnKind.NAME -> if (i.symbol != i.word || i.clue.isBlank() || i.word in i.clue || i.clueSaid.first.isBlank() || i.clue.count { it in '\u0C80'..'\u0CFF' } != i.clueSaid.second.length) bad("needs one way of writing, and a clue in English that does not name it and has one Kannada word at most")
                    KnKind.NUMBER -> if (i.symbol != i.count.toString().map { '\u0CE6' + (it - '0') }.joinToString("")) bad("the number is not ${i.count}")
                }
            }
        }
    }

    companion object {
        /** Known at the first try on this many different days. */
        const val KNOWN = 2
        const val AGAIN = 3
        const val PRACTICE = 6
        private val DAYS = listOf(0, 1, 3, 7, 14, 30)

        /** Letters whose shapes are close to each other. */
        val LOOK_ALIKE = listOf("ಅಆ", "ಇಈ", "ಉಊ", "ಎಏಐ", "ಒಓಔ", "ಪಫಷ", "ಬಭ", "ದಧಥ", "ಡಢ", "ರಠ", "ವಮ", "ಚಛ", "ಸನ", "ಲಳ").map { g -> g.map { it.toString() } }
        private val PARTNERS = listOf(listOf("ಿ", "ೀ"), listOf("ು", "ೂ"), listOf("ೆ", "ೇ"), listOf("ೊ", "ೋ"), listOf("ೈ", "ೌ"))

        /**
         * [firstTry] holds only answers that showed something. A miss brings the thing back at once and the box goes down by one.
         * A right answer counts once a day, because knowing it again five minutes later proves little.
         */
        fun after(marks: Map<String, KnMark>, met: Collection<String>, firstTry: List<Pair<String, Boolean>>, now: Long): Map<String, KnMark> {
            val out = marks.toMutableMap()
            met.forEach { out.putIfAbsent(it, KnMark(0, now)) }
            firstTry.groupBy({ it.first }, { it.second }).forEach { (id, l) ->
                val old = out[id] ?: KnMark(0, now)
                out[id] = when {
                    false in l -> KnMark((old.box - 1).coerceAtLeast(0), now, old.missed + l.count { !it })
                    old.dueMs <= now -> (old.box + 1).coerceAtMost(DAYS.lastIndex).let { KnMark(it, now + DAYS[it] * MasteryTracker.DAY_MS, old.missed) }
                    else -> old
                }
            }
            return out
        }

        fun parse(json: String): Kannada {
            val root = JSONObject(json)
            fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
            return Kannada(root.getJSONArray("sets").objects().map { s ->
                KnSet(s.getString("id"), s.getString("title"), s.getString("english"), s.getJSONArray("items").objects().map { o ->
                    KnItem(o.getString("id"), KnKind.valueOf(o.getString("kind")), o.getString("symbol"), o.getString("say"), o.getString("word"), o.getString("roman"), o.getString("english"), o.getString("emoji"),
                        o.optString("sign", ""), o.optBoolean("inside"), o.optInt("count"), o.optString("clue"))
                })
            }, ContentReview.valueOf(root.optString("review", "DRAFT")))
        }
    }
}

/** Keeps what each child knows in Kannada. */
class KannadaBook(private val store: KeyValueStore) {
    fun of(learner: String): Map<String, KnMark> = runCatching {
        val o = JSONObject(store.getString(key(learner)) ?: return emptyMap())
        o.keys().asSequence().associateWith { k -> o.getJSONArray(k).let { KnMark(it.getInt(0), it.getLong(1), it.getInt(2)) } }
    }.getOrDefault(emptyMap())

    fun save(learner: String, marks: Map<String, KnMark>) =
        store.putString(key(learner), JSONObject().also { o -> marks.forEach { (k, m) -> o.put(k, JSONArray(listOf(m.box, m.dueMs, m.missed))) } }.toString())

    fun forget(learner: String) = store.remove(key(learner))

    private fun key(learner: String) = "kannada_v1_$learner"
}
