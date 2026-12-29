package com.example.kidstracer.features.worksheet.engine

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.sketch.SketchStroke
import org.json.JSONArray
import org.json.JSONObject
import java.util.TimeZone

/** One time that a letter was traced: on which day, how well (0..100), and how many strokes went the wrong way. */
data class LetterTry(val day: Int, val score: Int, val wrongWay: Int) { val good: Boolean get() = score >= WritingBook.GOOD && wrongWay == 0 }

/** Steps that are done, the last few tries of every letter, and the child's own first and latest writing. One child, one entry. */
class WritingBook(
    private val store: KeyValueStore,
    private val now: () -> Long = { System.currentTimeMillis() },
    private val zoneOffsetMs: (Long) -> Long = { TimeZone.getDefault().getOffset(it).toLong() },
) {
    fun today(): Int = ((now() + zoneOffsetMs(now())) / 86_400_000L).toInt()

    fun done(learner: String): Set<String> = read(learner).optJSONObject("steps")?.keys()?.asSequence()?.toSet().orEmpty()

    fun finish(learner: String, step: String) = change(learner) { part(it, "steps").put(step, today()) }

    /** Letters and numbers only: a pattern is practised for the hand and does not come back by itself. */
    fun add(learner: String, letter: Char, score: Int, wrongWay: Int) {
        if (letter !in 'a'..'z' && letter !in 'A'..'Z' && letter !in '0'..'9') return
        change(learner) { o ->
            val all = part(o, "letters")
            val old = all.optJSONArray(letter.toString()) ?: JSONArray()
            // One entry for each day: the first try of that day, because it shows what stayed.
            if (old.length() > 0 && old.getJSONArray(old.length() - 1).getInt(0) == today()) return@change
            val list = (0 until old.length()).map { old.getJSONArray(it) }.plusElement(JSONArray(listOf(today(), score, wrongWay)))
            all.put(letter.toString(), JSONArray().also { a -> list.takeLast(KEEP).forEach(a::put) })
        }
    }

    fun letters(learner: String): Map<Char, List<LetterTry>> {
        val o = read(learner).optJSONObject("letters") ?: return emptyMap()
        return o.keys().asSequence().filter { it.length == 1 }.associate { k ->
            val a = o.getJSONArray(k)
            k[0] to (0 until a.length()).map { i -> a.getJSONArray(i).let { LetterTry(it.getInt(0), it.getInt(1), it.getInt(2)) } }
        }
    }

    /** Letters to write again today, the hardest first. */
    fun due(learner: String): List<Char> = due(letters(learner), today())

    /** Keeps [ink] as the latest writing of [step]. The first one stays, so that the child sees how it changed. */
    fun keepInk(learner: String, step: String, ink: List<SketchStroke>) = change(learner) { o ->
        val all = part(o, "ink"); val mine = all.optJSONObject(step) ?: JSONObject().also { all.put(step, it) }
        val page = SavedWork.encodePages(listOf(ink)).toString()
        mine.put(if (mine.has("first")) "last" else "first", page).put("t", now())
        // The oldest go first when there are too many.
        while (all.length() > KEEP_INK) all.remove(all.keys().asSequence().minByOrNull { all.getJSONObject(it).optLong("t") } ?: break)
    }

    /** The first and the latest writing of [step]; the second is null after one try. */
    fun ink(learner: String, step: String): Pair<List<SketchStroke>, List<SketchStroke>?>? = runCatching {
        val o = read(learner).optJSONObject("ink")?.optJSONObject(step) ?: return null
        fun page(k: String) = SavedWork.decodePages(JSONArray(o.getString(k))).first()
        page("first") to if (o.has("last")) page("last") else null
    }.getOrNull()

    fun forget(learner: String) = store.remove(key(learner))

    /** Steps and scores go. The child's own first and latest writing stays. */
    fun clearPractice(learner: String) { val ink = read(learner).optJSONObject("ink"); if (ink == null) forget(learner) else store.putString(key(learner), JSONObject().put("ink", ink).toString()) }

    private fun part(o: JSONObject, name: String) = o.optJSONObject(name) ?: JSONObject().also { o.put(name, it) }
    private fun read(learner: String): JSONObject = store.getString(key(learner))?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
    private fun change(learner: String, how: (JSONObject) -> Unit) { val o = read(learner); how(o); store.putString(key(learner), o.toString()) }
    private fun key(learner: String) = "writing_v1_$learner"

    companion object {
        /** From here a letter counts as well written. The same line as three stars. */
        const val GOOD = 80
        const val KEEP = 6
        const val KEEP_INK = 12
        /** Days until a letter comes back, after one, two and more good days in a row. Starting values, not checked with children. */
        private val WAIT = listOf(3, 7, 21)

        fun due(letters: Map<Char, List<LetterTry>>, today: Int): List<Char> = letters.filterValues { t ->
            val last = t.lastOrNull() ?: return@filterValues false
            val run = t.reversed().takeWhile { it.good }.size
            today - last.day >= if (run == 0) 1 else WAIT[minOf(run, WAIT.size) - 1]
        }.entries.sortedWith(compareBy({ it.value.last().good }, { it.value.last().score }, { it.value.last().day })).map { it.key }
    }
}
